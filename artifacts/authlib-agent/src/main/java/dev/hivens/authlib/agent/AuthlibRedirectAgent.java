package dev.hivens.authlib.agent;

import java.io.ByteArrayOutputStream;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.nio.charset.StandardCharsets;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A -javaagent that points the game's authlib at a service that stands in for
 * Mojang's sessions, as its classes are loaded, so a game joins that service's
 * servers and shows its skins WITHOUT a patched authlib jar. Which service it is
 * stands in the agent's options alone, see {@link #parse}: without any it leaves
 * authlib as shipped.
 *
 * authlib is a library loaded early, which an agent's {@link ClassFileTransformer}
 * can rewrite before the class is used -- something a Forge coremod / Mixin cannot
 * reliably do (the same reason the ecosystem's third-party-auth tool,
 * authlib-injector, is also an agent). This rewrites only constant-pool strings --
 * the join, hasJoined and profile URLs (the profile fetch is what loads skins/capes)
 * plus the texture-domain whitelist -- so request bodies stay standard Yggdrasil,
 * and, where the options ask for it, what authlib does with an answer.
 * Deliberately ASM-free / zero-dependency so the jar is a
 * plain Java 8 agent that loads in any game JVM (legacy 1.7.10 / 1.12.2 .. 1.21).
 *
 * Modern (authlib 6.x+) join is already redirected by the game's own properties,
 * {@code minecraft.api.session.host} up to authlib 9 and
 * {@code minecraft.api.discovery.host} from authlib 10; there this covers what the
 * properties cannot: the texture whitelist up to authlib 9 (a hardcoded list with no
 * system-property override), the join-response parsing, which an answer with a body would
 * otherwise abort (see {@link #tolerateJoinResponse}), and the skin signature
 * verdict, which a signature that is not Mojang's would otherwise make invalid so the
 * client drops every skin (see {@link #forceSignedTextures}). Every failure is
 * swallowed -- an agent must never take the game down.
 */
public final class AuthlibRedirectAgent {

    private AuthlibRedirectAgent() {}

    // authlib classes that carry the constants we move (internal slash form).
    private static final String LEGACY_SESSION = "com/mojang/authlib/yggdrasil/YggdrasilMinecraftSessionService";
    private static final String SERVICES_SESSION = "com/mojang/authlib/services/MinecraftServicesSessionService";
    private static final String MODERN_TEXTURES = "com/mojang/authlib/yggdrasil/TextureUrlChecker";
    private static final String TEXTURES_METHOD = "getTextures";
    private static final String JOIN_METHOD = "joinServer";
    private static final String MCE_CLASS = "com/mojang/authlib/exceptions/MinecraftClientException";
    private static final String MCE_TO_AUTH = "toAuthenticationException";
    private static final String UNPACK_METHOD = "unpackTextures";
    private static final String SIG_STATE_CLASS = "com/mojang/authlib/SignatureState";
    private static final String SIG_STATE_SIGNED = "SIGNED";
    private static final String SIG_STATE_METHOD = "getPropertySignatureState";

    // The constants of authlib that are moved.
    private static final String MOJANG_JOIN = "https://sessionserver.mojang.com/session/minecraft/join";
    private static final String MOJANG_HAS_JOINED = "https://sessionserver.mojang.com/session/minecraft/hasJoined";
    private static final String MOJANG_PROFILE = "https://sessionserver.mojang.com/session/minecraft/profile/";
    // The texture-host whitelist: two suffixes up to authlib 7.0.61, one host compared for equality from 7.0.63.
    private static final String MOJANG_SKIN_DOMAIN = ".minecraft.net";
    private static final String MOJANG_OTHER_SKIN_DOMAIN = ".mojang.com";
    private static final String MOJANG_SKIN_HOST = "textures.minecraft.net";

    /** JVM agent entry point (Premain-Class in the jar manifest). */
    public static void premain(String agentArgs, Instrumentation inst) {
        try {
            Redirect redirect = parse(agentArgs);
            if (redirect.isEmpty()) {
                System.err.println("[authlib-agent] started with nothing to redirect to, authlib is left as shipped");
                return;
            }
            inst.addTransformer(new Redirector(redirect));
        } catch (Throwable t) {
            // An agent must never break the launch, and must not fail without a
            // word either: with no transformer the game talks to the upstream
            // endpoints, the server refuses the join, and this line is the only
            // trace on the player's machine of why.
            System.err.println("[authlib-agent] could not register the redirect, authlib is left as shipped: " + t);
        }
    }

    /** What the options of the agent ask for. */
    static final class Redirect {
        /** The constants of authlib, each with what stands there instead, in UTF-8. */
        final Map<String, byte[]> replacements = new HashMap<String, byte[]>();

        /** Whether skins that Mojang did not sign are shown. */
        boolean unsignedTextures;

        /** Whether a join answered with a body, where Mojang answers with none, is a join. */
        boolean joinAnswersBody;

        boolean movesSkins() {
            return replacements.containsKey(MOJANG_SKIN_HOST) || replacements.containsKey(MOJANG_SKIN_DOMAIN);
        }

        boolean isEmpty() {
            return replacements.isEmpty() && !unsignedTextures && !joinAnswersBody;
        }

        private void put(String constant, String instead) {
            replacements.put(constant, instead.getBytes(StandardCharsets.UTF_8));
        }
    }

    /**
     * Reads the options: {@code key=value} pairs with commas between them, the value in
     * percent-encoding, so a comma or a percent sign of its own is written {@code %2C}
     * or {@code %25} and {@code = ? & :} stand as they are. Each key may be left out, and
     * then that part of authlib stays as shipped.
     *
     * <ul>
     * <li>{@code join}, {@code hasJoined}: the addresses of the two calls.
     * <li>{@code profile}: what the profile's address starts with. The game writes the
     *     uuid right behind it and then {@code &unsigned=} or {@code ?unsigned=}, by
     *     whether there is a query already.
     * <li>{@code skinHost}: the one host skins come from, for an authlib that compares it whole.
     * <li>{@code skinDomain}: a domain skins come from any host of, for an older one.
     *     Given twice for two, which is as many as it has room for.
     * <li>{@code unsignedTextures}, {@code joinAnswersBody}: {@code true} to have them.
     * </ul>
     *
     * A pair that cannot be read is told of and left out, and the rest of them hold.
     */
    static Redirect parse(String agentArgs) {
        Redirect redirect = new Redirect();
        List<String> domains = new ArrayList<String>();
        for (String pair : agentArgs == null ? new String[0] : agentArgs.trim().split(",")) {
            if (pair.isEmpty()) continue;
            int eq = pair.indexOf('=');
            String key = eq < 0 ? pair : pair.substring(0, eq);
            String value;
            try {
                value = eq < 0 ? "" : decode(pair.substring(eq + 1));
            } catch (IllegalArgumentException e) {
                value = "";
            }
            if (value.isEmpty()) {
                System.err.println("[authlib-agent] the option '" + key + "' has no value that can be read, left out");
                continue;
            }
            switch (key) {
                case "join": redirect.put(MOJANG_JOIN, value); break;
                case "hasJoined": redirect.put(MOJANG_HAS_JOINED, value); break;
                case "profile": redirect.put(MOJANG_PROFILE, value); break;
                case "skinHost": redirect.put(MOJANG_SKIN_HOST, value); break;
                case "skinDomain": domains.add(value.startsWith(".") ? value : "." + value); break;
                case "unsignedTextures": redirect.unsignedTextures = "true".equals(value); break;
                case "joinAnswersBody": redirect.joinAnswersBody = "true".equals(value); break;
                default: System.err.println("[authlib-agent] there is no option '" + key + "', left out");
            }
        }
        if (!domains.isEmpty()) {
            redirect.put(MOJANG_SKIN_DOMAIN, domains.get(0));
            // One domain stands in both places: what is left of Mojang's would allow skins from there.
            redirect.put(MOJANG_OTHER_SKIN_DOMAIN, domains.get(domains.size() > 1 ? 1 : 0));
        }
        if (domains.size() > 2) {
            System.err.println("[authlib-agent] authlib has room for two skin domains, the others are left out");
        }
        return redirect;
    }

    /** Percent-decoding and nothing more: a plus sign is a plus sign, which it is not to URLDecoder. */
    private static String decode(String value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(value.length());
        byte[] raw = value.getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < raw.length; i++) {
            if (raw[i] != '%') {
                out.write(raw[i]);
                continue;
            }
            int high = i + 2 < raw.length ? Character.digit((char) raw[i + 1], 16) : -1;
            int low = i + 2 < raw.length ? Character.digit((char) raw[i + 2], 16) : -1;
            if (high < 0 || low < 0) throw new IllegalArgumentException("a percent sign with no two digits behind it");
            out.write(high * 16 + low);
            i += 2;
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static final class Redirector implements ClassFileTransformer {
        private final Redirect redirect;

        Redirector(Redirect redirect) { this.redirect = redirect; }

        @Override
        public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
                                ProtectionDomain protectionDomain, byte[] classfileBuffer) {
            if (className == null) return null;
            boolean session = className.equals(LEGACY_SESSION) || className.equals(SERVICES_SESSION);
            if (!session && !(className.equals(MODERN_TEXTURES) && redirect.movesSkins())) return null;
            try {
                byte[] out = session
                    ? rewriteConstants(classfileBuffer, redirect.replacements)
                    : redirectTextureDomains(classfileBuffer, redirect.replacements);
                // Each of the three finds nothing in an authlib of the other kind and leaves it.
                if (session && redirect.unsignedTextures) out = acceptUnsignedTextures(out);
                if (session && redirect.joinAnswersBody) out = tolerateJoinResponse(out);
                if (session && redirect.unsignedTextures) out = forceSignedTextures(out);
                return out == classfileBuffer ? null : out;
            } catch (Throwable t) {
                // Leave the original class on any trouble, and say which one: a class
                // left as shipped means a join or a skin that goes to the upstream.
                System.err.println("[authlib-agent] could not rewrite " + className + ", left as shipped: " + t);
                return null;
            }
        }
    }

    /**
     * The texture-domain whitelist is repointed by constant swap alone -- there is no
     * bytecode patch to fall back on -- so a class that matched nothing was rewritten
     * in name only, and nothing says so.
     *
     * The list has changed its shape once already: two suffixes up to authlib 7.0.61,
     * one exact host from 7.0.63. A third shape would refuse every skin of the service
     * while the join goes on working, which cannot be told from inside the game.
     * From authlib 10 there is no such class: the list is in the discovery document.
     */
    static byte[] redirectTextureDomains(byte[] classBytes, Map<String, byte[]> replacements) {
        byte[] out = rewriteConstants(classBytes, replacements);
        if (out == classBytes) {
            System.err.println("[authlib-agent] TextureUrlChecker carries none of the domain constants this "
                + "agent redirects; the service's "
                + "skin URLs will be refused and every player renders as the default skin");
        }
        return out;
    }

    /**
     * Replaces matching {@code CONSTANT_Utf8} entries in [classBytes] with the
     * mapped UTF-8 bytes; non-matching entries are copied byte-for-byte (so
     * modified-UTF-8 entries are never re-encoded), and everything after the
     * constant pool is copied verbatim -- the class references constants by index,
     * not file offset, so re-lengthing a Utf8 entry is safe. Returns the input
     * array unchanged when nothing matched.
     */
    static byte[] rewriteConstants(byte[] classBytes, Map<String, byte[]> replacements) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(classBytes.length + 64);
        out.write(classBytes, 0, 8); // magic(4) + minor(2) + major(2)
        int p = 8;
        int cpCount = u2(classBytes, p); p += 2;
        writeU2(out, cpCount);

        boolean changed = false;
        int i = 1;
        while (i < cpCount) {
            int tag = classBytes[p] & 0xFF; p += 1;
            out.write(tag);
            switch (tag) {
                case 1: { // Utf8
                    int len = u2(classBytes, p); p += 2;
                    byte[] rep = replacements.get(new String(classBytes, p, len, StandardCharsets.UTF_8));
                    if (rep != null) {
                        writeU2(out, rep.length); out.write(rep, 0, rep.length);
                        changed = true;
                    } else {
                        writeU2(out, len); out.write(classBytes, p, len);
                    }
                    p += len; i += 1; break;
                }
                case 5: case 6: // Long / Double: 8 bytes AND take two pool slots
                    out.write(classBytes, p, 8); p += 8; i += 2; break;
                case 7: case 8: case 16: case 19: case 20: // Class/String/MethodType/Module/Package
                    out.write(classBytes, p, 2); p += 2; i += 1; break;
                case 15: // MethodHandle
                    out.write(classBytes, p, 3); p += 3; i += 1; break;
                case 3: case 4: case 9: case 10: case 11: case 12: case 17: case 18:
                    out.write(classBytes, p, 4); p += 4; i += 1; break;
                default:
                    throw new IllegalStateException("unknown constant-pool tag " + tag);
            }
        }
        if (!changed) return classBytes;
        out.write(classBytes, p, classBytes.length - p); // body after the constant pool, verbatim
        return out.toByteArray();
    }

    /**
     * Neutralises the secure-texture gate in the legacy
     * {@code YggdrasilMinecraftSessionService.getTextures(GameProfile, boolean)}.
     * That method, when its {@code requireSecure} argument is true (which vanilla
     * {@code NetworkPlayerInfo} passes for every other player), demands the texture
     * property carry a valid Mojang signature before it loads the skin. A service that
     * serves them unsigned cannot give one, so the join works but other players render as the default
     * skin. The sole {@code iload_2} (requireSecure) that feeds the gate is rewritten
     * to {@code iconst_0}, so the following {@code ifeq} always branches past the
     * check straight to the decode + (already-repointed) whitelist step. The swap is
     * length- and stack-preserving, so no offsets, exception table, or stack-map need
     * touching. Returns [classBytes] untouched, and never throws, when the gate is
     * not patched: silently if the method is simply absent (e.g. modern authlib),
     * but with one stderr breadcrumb if the method is present yet its gate could not
     * be located -- the legacy shape changed under us, so other players' skins will
     * silently fall back to default while the join (URL rewrite) still works.
     */
    static byte[] acceptUnsignedTextures(byte[] classBytes) {
        int cpCount = u2(classBytes, 8);
        String[] utf8 = new String[cpCount];
        int p = readConstantPool(classBytes, utf8);
        p += 6; // access_flags + this_class + super_class
        int ifaces = u2(classBytes, p); p += 2 + ifaces * 2;
        int fields = u2(classBytes, p); p += 2;
        for (int f = 0; f < fields; f++) p = skipMember(classBytes, p, utf8, null);
        int methods = u2(classBytes, p); p += 2;
        int[] gate = { -1, 0 }; // [0] requireSecure gate offset; [1] set once getTextures(...Z) is seen
        for (int m = 0; m < methods && gate[0] < 0; m++) {
            p = skipMember(classBytes, p, utf8, gate);
        }
        if (gate[0] < 0) {
            if (gate[1] != 0) {
                System.err.println("[authlib-agent] legacy getTextures present but its requireSecure "
                    + "gate was not found; other players' skins may not load");
            }
            return classBytes;
        }
        byte[] copy = classBytes.clone();
        copy[gate[0]] = 0x03; // iconst_0
        return copy;
    }

    /**
     * Lets the modern (6.x+) join path take an answer with a body. A service may
     * answer a successful join with HTTP 200 and the profile
     * as the body, where Yggdrasil answers 204 with none; vanilla modern
     * {@code joinServer} posts expecting no payload, chokes parsing the unexpected
     * body, and rethrows -- so the join dies CLIENT-side after the service has already
     * accepted it. This has vanilla catch that {@code MinecraftClientException} and
     * simply return, by nop-ing the rethrow ({@code aload ; invokevirtual toAuthenticationException ;
     * athrow}) so the handler falls through into the {@code return} that follows.
     * What it costs: a real transport failure on join is swallowed too and
     * surfaces later as the server kicking the unverified session.
     *
     * The handler bytecode is identical across authlib 6.0.54 / 7.0.63 / 9.0.75 / 13.0.85
     * ({@code astore 5; aload 5; invokevirtual; athrow; return}). Nop-ing keeps
     * every length, so offsets, the exception table and the stack-map stay valid;
     * falling into the return meets its declared frame (empty stack, and the
     * handler's extra local verifies against the frame's implicit top padding).
     * A class with no {@code MinecraftClientException} in its pool (legacy authlib,
     * whose Gson parsing tolerates a body already) is returned untouched
     * silently; a modern {@code joinServer} whose shape moved leaves a stderr
     * breadcrumb instead of a patch.
     */
    static byte[] tolerateJoinResponse(byte[] classBytes) {
        int cpCount = u2(classBytes, 8);
        String[] utf8 = new String[cpCount];
        int[] tags = new int[cpCount];
        int[] refA = new int[cpCount];
        int[] refB = new int[cpCount];
        int p = readConstantPool(classBytes, utf8, tags, refA, refB);
        boolean modern = false;
        for (int i = 1; i < cpCount && !modern; i++) modern = MCE_CLASS.equals(utf8[i]);
        if (!modern) return classBytes;
        p += 6; // access_flags + this_class + super_class
        int ifaces = u2(classBytes, p); p += 2 + ifaces * 2;
        int fields = u2(classBytes, p); p += 2;
        for (int f = 0; f < fields; f++) p = skipMember(classBytes, p, utf8, null);
        int methods = u2(classBytes, p); p += 2;
        boolean joinSeen = false;
        for (int m = 0; m < methods; m++) {
            p += 2; // access_flags
            int nameIdx = u2(classBytes, p); p += 2;
            int descIdx = u2(classBytes, p); p += 2;
            int attrs = u2(classBytes, p); p += 2;
            boolean target = JOIN_METHOD.equals(utf8[nameIdx]) && utf8[descIdx].endsWith(")V");
            if (target) joinSeen = true;
            for (int a = 0; a < attrs; a++) {
                int anIdx = u2(classBytes, p); p += 2;
                int alen = u4(classBytes, p); p += 4;
                if (target && "Code".equals(utf8[anIdx])) {
                    int at = findRethrowSite(classBytes, p + 8, u4(classBytes, p + 4), utf8, tags, refA, refB);
                    if (at >= 0) {
                        byte[] copy = classBytes.clone();
                        int aloadLen = (copy[at] & 0xFF) == 0x19 ? 2 : 1;
                        for (int i = at; i < at + aloadLen + 4; i++) copy[i] = 0x00; // nop over aload + invokevirtual + athrow
                        return copy;
                    }
                }
                p += alen;
            }
        }
        if (joinSeen) {
            System.err.println("[authlib-agent] modern joinServer present but its rethrow was not found; "
                + "a non-Yggdrasil join response will still abort the join");
        }
        return classBytes;
    }

    /**
     * Absolute offset of the {@code aload} that starts the
     * {@code aload ; invokevirtual MinecraftClientException.toAuthenticationException ;
     * athrow ; return} sequence within the code, or -1. The trailing {@code return}
     * is part of the match: it is what the nop-ed handler falls into, so its
     * presence (with its existing stack-map frame) is what makes the patch safe.
     */
    private static int findRethrowSite(byte[] b, int codeStart, int codeLen,
                                       String[] utf8, int[] tags, int[] refA, int[] refB) {
        int pc = 0, prevPc = -1;
        while (pc < codeLen) {
            int op = b[codeStart + pc] & 0xFF;
            if (op == 0xB6 && prevPc >= 0 && pc + 4 < codeLen
                    && (b[codeStart + pc + 3] & 0xFF) == 0xBF   // athrow
                    && (b[codeStart + pc + 4] & 0xFF) == 0xB1) { // return it falls into
                int prevOp = b[codeStart + prevPc] & 0xFF;
                boolean prevIsAload = prevOp == 0x19 || (prevOp >= 0x2A && prevOp <= 0x2D);
                if (prevIsAload && isMceToAuthRef(u2(b, codeStart + pc + 1), utf8, tags, refA, refB)) {
                    return codeStart + prevPc;
                }
            }
            prevPc = pc;
            pc += insnLen(b, codeStart, pc);
        }
        return -1;
    }

    /**
     * Lets the modern (6.x+) skin path take textures Mojang did not sign. A service
     * may put a dummy one-byte signature on its texture properties, and vanilla
     * {@code unpackTextures} computes {@link com.mojang.authlib.SignatureState#INVALID}
     * (verification throws "Bad signature length: got 1 but was expecting 512") and
     * hands that state to the client's SkinManager, which then drops the skin --
     * every player renders as a default Steve/Alex while the join itself works.
     * This puts a constant {@code SignatureState.SIGNED} in place of the
     * {@code getPropertySignatureState(property)} call at the top of
     * {@code unpackTextures}: the three instructions
     * {@code aload_0 ; aload_1 ; invokevirtual getPropertySignatureState} become
     * {@code nop ; nop ; getstatic SignatureState.SIGNED}, and the existing
     * {@code astore} stores SIGNED. The whitelist / http-scheme checks that follow
     * are untouched (the agent already repoints the texture domain), so only the
     * signature verdict changes.
     *
     * Length-, stack- and frame-preserving: both the removed call and the inserted
     * getstatic leave exactly one {@code SignatureState} on the stack for the store,
     * and the edit sits before {@code unpackTextures}'s decode try-block so no
     * exception table or stack-map entry moves. The {@code SignatureState.SIGNED}
     * field is already in the pool (vanilla {@code getPropertySignatureState} returns
     * it), so no constant is added. A class with no {@code unpackTextures} or no
     * SIGNED field (legacy authlib) is returned untouched silently; an
     * {@code unpackTextures} whose call shape moved leaves a stderr breadcrumb.
     */
    static byte[] forceSignedTextures(byte[] classBytes) {
        int cpCount = u2(classBytes, 8);
        String[] utf8 = new String[cpCount];
        int[] tags = new int[cpCount];
        int[] refA = new int[cpCount];
        int[] refB = new int[cpCount];
        int p = readConstantPool(classBytes, utf8, tags, refA, refB);
        int signedIdx = findSignedStateFieldref(utf8, tags, refA, refB);
        if (signedIdx < 0) return classBytes; // not the modern session-service shape
        p += 6; // access_flags + this_class + super_class
        int ifaces = u2(classBytes, p); p += 2 + ifaces * 2;
        int fields = u2(classBytes, p); p += 2;
        for (int f = 0; f < fields; f++) p = skipMember(classBytes, p, utf8, null);
        int methods = u2(classBytes, p); p += 2;
        boolean unpackSeen = false;
        for (int m = 0; m < methods; m++) {
            p += 2; // access_flags
            int nameIdx = u2(classBytes, p); p += 2;
            p += 2; // descriptor
            int attrs = u2(classBytes, p); p += 2;
            boolean target = UNPACK_METHOD.equals(utf8[nameIdx]);
            if (target) unpackSeen = true;
            for (int a = 0; a < attrs; a++) {
                int anIdx = u2(classBytes, p); p += 2;
                int alen = u4(classBytes, p); p += 4;
                if (target && "Code".equals(utf8[anIdx])) {
                    int at = findSignatureStateCall(classBytes, p + 8, u4(classBytes, p + 4), tags, refA, refB, utf8);
                    if (at >= 0) {
                        byte[] copy = classBytes.clone();
                        copy[at]     = 0x00;                      // aload_0 -> nop
                        copy[at + 1] = 0x00;                      // aload_1 -> nop
                        copy[at + 2] = (byte) 0xB2;               // invokevirtual -> getstatic
                        copy[at + 3] = (byte) ((signedIdx >> 8) & 0xFF);
                        copy[at + 4] = (byte) (signedIdx & 0xFF); // ... SignatureState.SIGNED
                        return copy;
                    }
                }
                p += alen;
            }
        }
        if (unpackSeen) {
            System.err.println("[authlib-agent] modern unpackTextures present but its signature-state call "
                + "was not found; the service's skins will render as default (invalid signature)");
        }
        return classBytes;
    }

    /**
     * Absolute offset of the {@code aload_0} that begins
     * {@code aload_0 ; aload_1 ; invokevirtual getPropertySignatureState}, or -1.
     * Matching the aload_0/aload_1 prefix pins it to the {@code this.getProperty...
     * (property)} call the store consumes, not some other reference to the method.
     */
    private static int findSignatureStateCall(byte[] b, int codeStart, int codeLen,
                                              int[] tags, int[] refA, int[] refB, String[] utf8) {
        int pc = 0;
        while (pc < codeLen) {
            int op = b[codeStart + pc] & 0xFF;
            // invokevirtual (real authlib) or invokespecial (a build that emits
            // the private-method call as B7) -- identical stack effect, and the
            // rewrite replaces the opcode with getstatic regardless.
            if ((op == 0xB6 || op == 0xB7) && pc >= 2                  // room for the aload_0/aload_1 prefix
                    && (b[codeStart + pc - 2] & 0xFF) == 0x2A          // aload_0
                    && (b[codeStart + pc - 1] & 0xFF) == 0x2B          // aload_1
                    && isNamedMethodref(u2(b, codeStart + pc + 1), SIG_STATE_METHOD, tags, refA, refB, utf8)) {
                return codeStart + pc - 2;
            }
            pc += insnLen(b, codeStart, pc);
        }
        return -1;
    }

    /** Pool index of the {@code SignatureState.SIGNED} Fieldref, or -1. */
    private static int findSignedStateFieldref(String[] utf8, int[] tags, int[] refA, int[] refB) {
        for (int i = 1; i < tags.length; i++) {
            if (tags[i] != 9) continue; // Fieldref
            int classIdx = refA[i];
            int natIdx = refB[i];
            if (classIdx <= 0 || classIdx >= tags.length || tags[classIdx] != 7) continue;
            if (natIdx <= 0 || natIdx >= tags.length || tags[natIdx] != 12) continue;
            if (SIG_STATE_CLASS.equals(utf8[refA[classIdx]]) && SIG_STATE_SIGNED.equals(utf8[refA[natIdx]])) {
                return i;
            }
        }
        return -1;
    }

    /** Whether pool entry [idx] is a Methodref whose method name is [name]. */
    private static boolean isNamedMethodref(int idx, String name, int[] tags, int[] refA, int[] refB, String[] utf8) {
        if (idx <= 0 || idx >= tags.length || tags[idx] != 10) return false;
        int natIdx = refB[idx];
        if (natIdx <= 0 || natIdx >= tags.length || tags[natIdx] != 12) return false;
        return name.equals(utf8[refA[natIdx]]);
    }

    /** Whether pool entry [idx] is a Methodref to {@code MinecraftClientException.toAuthenticationException}. */
    private static boolean isMceToAuthRef(int idx, String[] utf8, int[] tags, int[] refA, int[] refB) {
        if (idx <= 0 || idx >= tags.length || tags[idx] != 10) return false;
        int classIdx = refA[idx];
        int natIdx = refB[idx];
        if (classIdx <= 0 || classIdx >= tags.length || tags[classIdx] != 7) return false;
        if (natIdx <= 0 || natIdx >= tags.length || tags[natIdx] != 12) return false;
        return MCE_CLASS.equals(utf8[refA[classIdx]]) && MCE_TO_AUTH.equals(utf8[refA[natIdx]]);
    }

    /** Fills [utf8] (indexed by pool entry) and returns the offset just past the constant pool. */
    private static int readConstantPool(byte[] b, String[] utf8) {
        int n = utf8.length;
        return readConstantPool(b, utf8, new int[n], new int[n], new int[n]);
    }

    /**
     * As {@link #readConstantPool(byte[], String[])}, additionally recording each
     * entry's tag and its two u2 operands ([refA]/[refB]: class + name-and-type for
     * a Methodref, name + descriptor for a NameAndType, name for a Class), which is
     * what {@link #tolerateJoinResponse} needs to resolve an invokevirtual operand
     * back to a class/method name pair.
     */
    private static int readConstantPool(byte[] b, String[] utf8, int[] tags, int[] refA, int[] refB) {
        int cpCount = u2(b, 8);
        int p = 10; // 4 magic + 2 minor + 2 major + 2 cpCount
        int i = 1;
        while (i < cpCount) {
            int tag = b[p] & 0xFF; p += 1;
            tags[i] = tag;
            switch (tag) {
                case 1: { int len = u2(b, p); p += 2; utf8[i] = new String(b, p, len, StandardCharsets.UTF_8); p += len; i += 1; break; }
                case 5: case 6: p += 8; i += 2; break;
                case 7: case 8: case 16: case 19: case 20: refA[i] = u2(b, p); p += 2; i += 1; break;
                case 15: p += 3; i += 1; break;
                case 9: case 10: case 11: case 12: case 17: case 18:
                    refA[i] = u2(b, p); refB[i] = u2(b, p + 2); p += 4; i += 1; break;
                case 3: case 4: p += 4; i += 1; break;
                default: throw new IllegalStateException("unknown constant-pool tag " + tag);
            }
        }
        return p;
    }

    /**
     * Advances past one field/method member at [p], returning the next member's
     * offset. When [gateOut] is non-null and the member is the getTextures(...Z)
     * method, sets {@code gateOut[1]} to 1 (so the caller can tell "method absent"
     * from "method present, gate missing") and records the absolute offset of its
     * requireSecure iload_2 in {@code gateOut[0]}, leaving it -1 if not located.
     */
    private static int skipMember(byte[] b, int p, String[] utf8, int[] gateOut) {
        p += 2; // access_flags
        int nameIdx = u2(b, p); p += 2;
        int descIdx = u2(b, p); p += 2;
        int attrs = u2(b, p); p += 2;
        boolean target = gateOut != null
            && TEXTURES_METHOD.equals(utf8[nameIdx])
            && utf8[descIdx].endsWith("Z)Ljava/util/Map;");
        if (target) gateOut[1] = 1;
        for (int a = 0; a < attrs; a++) {
            int anIdx = u2(b, p); p += 2;
            int alen = u4(b, p); p += 4;
            if (target && gateOut[0] < 0 && "Code".equals(utf8[anIdx])) {
                int codeLen = u4(b, p + 4);       // after max_stack(2) + max_locals(2)
                gateOut[0] = findRequireSecureGate(b, p + 8, codeLen);
            }
            p += alen;
        }
        return p;
    }

    /** Offset of the {@code iload_2} immediately followed by {@code ifeq} within the code, or -1. */
    private static int findRequireSecureGate(byte[] b, int codeStart, int codeLen) {
        int pc = 0;
        while (pc < codeLen) {
            int op = b[codeStart + pc] & 0xFF;
            if (op == 0x1C && pc + 1 < codeLen && (b[codeStart + pc + 1] & 0xFF) == 0x99) {
                return codeStart + pc; // iload_2 (0x1C) immediately followed by ifeq (0x99)
            }
            pc += insnLen(b, codeStart, pc);
        }
        return -1;
    }

    /** Byte length of the JVM instruction at code-relative [pc]. */
    private static int insnLen(byte[] b, int codeStart, int pc) {
        int op = b[codeStart + pc] & 0xFF;
        switch (op) {
            case 0x10: case 0x12: case 0x15: case 0x16: case 0x17: case 0x18: case 0x19: // *push / *load <index>
            case 0x36: case 0x37: case 0x38: case 0x39: case 0x3A: case 0xA9: case 0xBC: // *store / ret / newarray
                return 2;
            case 0x11: case 0x13: case 0x14: case 0x84: // sipush / ldc_w / ldc2_w / iinc
            case 0xB2: case 0xB3: case 0xB4: case 0xB5: case 0xB6: case 0xB7: case 0xB8: // field / invoke
            case 0xBB: case 0xBD: case 0xC0: case 0xC1: case 0xC6: case 0xC7: // new / anewarray / (instance)of / ifnull(nonnull)
                return 3;
            case 0xC5: return 4; // multianewarray
            case 0xB9: case 0xBA: case 0xC8: case 0xC9: return 5; // invokeinterface/dynamic, goto_w, jsr_w
            case 0xC4: return (b[codeStart + pc + 1] & 0xFF) == 0x84 ? 6 : 4; // wide [iinc]
            case 0xAA: { // tableswitch
                int pad = (4 - ((pc + 1) & 3)) & 3;
                int tp = codeStart + pc + 1 + pad;
                int low = u4(b, tp + 4), high = u4(b, tp + 8);
                return 1 + pad + 12 + (high - low + 1) * 4;
            }
            case 0xAB: { // lookupswitch
                int pad = (4 - ((pc + 1) & 3)) & 3;
                int tp = codeStart + pc + 1 + pad;
                return 1 + pad + 8 + u4(b, tp + 4) * 8;
            }
            default:
                if (op >= 0x99 && op <= 0xA8) return 3; // if<cond> / if_<cmp> / goto / jsr
                return 1;
        }
    }

    private static int u2(byte[] b, int off) {
        return ((b[off] & 0xFF) << 8) | (b[off + 1] & 0xFF);
    }

    private static int u4(byte[] b, int off) {
        return ((b[off] & 0xFF) << 24) | ((b[off + 1] & 0xFF) << 16)
             | ((b[off + 2] & 0xFF) << 8) | (b[off + 3] & 0xFF);
    }

    private static void writeU2(ByteArrayOutputStream o, int v) {
        o.write((v >>> 8) & 0xFF);
        o.write(v & 0xFF);
    }
}
