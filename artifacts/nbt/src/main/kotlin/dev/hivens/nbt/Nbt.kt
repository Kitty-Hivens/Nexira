package dev.hivens.nbt

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.UTFDataFormatException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipException

/**
 * Minecraft's tag format, as its Java edition writes it to disk. `level.dat` is packed with gzip and `servers.dat` is
 * not, and [read] tells the two apart by itself.
 *
 * https://minecraft.wiki/w/NBT_format
 */
object Nbt {

    /**
     * The root of [stream], which is left open. Throws [NbtException] for anything that is not a whole tree of tags,
     * takes more than [maxBytes] once unpacked, holds more tags than that leaves memory for or is nested deeper than
     * [MAX_DEPTH], and whatever [stream] throws itself.
     */
    fun read(stream: InputStream, maxBytes: Long = MAX_BYTES): RootCompound {
        val raw = BufferedInputStream(stream)
        try {
            return Reader(DataInputStream(Budget(if (isGzip(raw)) BufferedInputStream(GZIPInputStream(raw)) else raw, maxBytes)), maxBytes * ROOM).root()
        } catch (e: EOFException) {
            throw NbtException("The data ends inside a tag", e)
        } catch (e: ZipException) {
            throw NbtException("The gzip is damaged", e)
        } catch (e: UTFDataFormatException) {
            throw NbtException("A name is not text", e)
        }
    }

    /** Writes [root] to [stream], which is left open, packed with gzip where [gzipped] says so. */
    fun write(stream: OutputStream, root: RootCompound, gzipped: Boolean) {
        val packed = if (gzipped) GZIPOutputStream(stream) else null
        val output = DataOutputStream(packed ?: stream)
        output.writeByte(TYPE_COMPOUND)
        output.writeUTF(root.name)
        output.writeCompoundPayload(root.value)
        output.flush()
        packed?.finish()
    }

    private fun isGzip(stream: BufferedInputStream): Boolean {
        stream.mark(2)
        val magic = stream.read() == 0x1F && stream.read() == 0x8B
        stream.reset()
        return magic
    }

    /** Refuses to give more than [left] bytes: a few kilobytes of gzip can unpack to gigabytes. */
    private class Budget(stream: InputStream, private var left: Long) : FilterInputStream(stream) {
        override fun read(): Int = super.read().also { if (it >= 0) spend(1) }

        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) spend(it) }

        private fun spend(bytes: Int) {
            left -= bytes
            if (left < 0) throw NbtException("The data is larger than it may be")
        }
    }

    /** [room] is how many bytes the tree may take in memory, roughly: an empty compound in a list is one byte of the file. */
    private class Reader(private val input: DataInputStream, private var room: Long) {
        private fun take(bytes: Int) {
            room -= bytes
            if (room < 0) throw NbtException("The data holds more tags than it may")
        }

        fun root(): RootCompound {
            val type = input.readByte().toInt()
            if (type != TYPE_COMPOUND) throw NbtException("The root is a tag of type $type, not a compound")
            // DataInput's strings are the format's: modified UTF-8, which UTF-8 misreads for an emoji.
            return RootCompound(input.readUTF(), compound(1))
        }

        private fun compound(depth: Int): NbtCompound {
            if (depth > MAX_DEPTH) throw NbtException("Tags are nested deeper than $MAX_DEPTH")
            take(COMPOUND_TAKES)
            val entries = LinkedHashMap<String, NbtValue>()
            while (true) {
                val type = input.readByte().toInt()
                if (type == TYPE_END) return NbtCompound(entries)
                take(ENTRY_TAKES)
                entries[input.readUTF()] = value(type, depth)
            }
        }

        private fun value(type: Int, depth: Int): NbtValue = when (type) {
            TYPE_BYTE -> NbtValue.Byte(input.readByte())
            TYPE_SHORT -> NbtValue.Short(input.readShort())
            TYPE_INT -> NbtValue.Int(input.readInt())
            TYPE_LONG -> NbtValue.Long(input.readLong())
            TYPE_FLOAT -> NbtValue.Float(input.readFloat())
            TYPE_DOUBLE -> NbtValue.Double(input.readDouble())
            TYPE_STRING -> NbtValue.String(input.readUTF())
            TYPE_COMPOUND -> NbtValue.Compound(compound(depth + 1))
            TYPE_LIST -> list(depth + 1)
            TYPE_BYTE_ARRAY -> NbtValue.ByteArray(grown(length(), ::ByteArray, ByteArray::copyOf, { it.size }) { array, at -> array[at] = input.readByte() })
            TYPE_INT_ARRAY -> NbtValue.IntArray(grown(length(), ::IntArray, IntArray::copyOf, { it.size }) { array, at -> array[at] = input.readInt() })
            TYPE_LONG_ARRAY -> NbtValue.LongArray(grown(length(), ::LongArray, LongArray::copyOf, { it.size }) { array, at -> array[at] = input.readLong() })
            else -> throw NbtException("There is no tag of type $type")
        }

        private fun list(depth: Int): NbtValue.List {
            if (depth > MAX_DEPTH) throw NbtException("Tags are nested deeper than $MAX_DEPTH")
            val type = input.readByte().toInt()
            val length = length()
            // Its elements take no bytes, so the budget would not stop a length made up.
            if (type == TYPE_END && length > 0) throw NbtException("A list of $length end tags")
            val items = ArrayList<NbtValue>(minOf(length, FIRST))
            repeat(length) {
                take(ITEM_TAKES)
                items += value(type, depth)
            }
            return NbtValue.List(type, items)
        }

        private fun length(): Int = input.readInt().also { if (it < 0) throw NbtException("A length of $it") }

        /** An array of [length], grown as its elements arrive: the length is the file's word, and may be a lie. */
        private inline fun <A> grown(length: Int, make: (Int) -> A, copy: (A, Int) -> A, size: (A) -> Int, read: (A, Int) -> Unit): A {
            var array = make(minOf(length, FIRST))
            for (at in 0 until length) {
                if (at == size(array)) array = copy(array, minOf(length.toLong(), at * 2L).toInt())
                read(array, at)
            }
            return array
        }
    }

    private fun DataOutputStream.writeCompoundPayload(c: NbtCompound) {
        for ((name, value) in c.entries) {
            writeByte(value.typeId)
            writeUTF(name)
            writePayload(value)
        }
        writeByte(TYPE_END)
    }

    private fun DataOutputStream.writePayload(v: NbtValue): Unit = when (v) {
        is NbtValue.Byte      -> writeByte(v.value.toInt())
        is NbtValue.Short     -> writeShort(v.value.toInt())
        is NbtValue.Int       -> writeInt(v.value)
        is NbtValue.Long      -> writeLong(v.value)
        is NbtValue.Float     -> writeFloat(v.value)
        is NbtValue.Double    -> writeDouble(v.value)
        is NbtValue.ByteArray -> { writeInt(v.value.size); write(v.value) }
        is NbtValue.String    -> writeUTF(v.value)
        is NbtValue.List      -> {
            writeByte(v.elementType)
            writeInt(v.items.size)
            v.items.forEach { writePayload(it) }
        }
        is NbtValue.Compound  -> writeCompoundPayload(v.value)
        is NbtValue.IntArray  -> { writeInt(v.value.size); v.value.forEach { writeInt(it) } }
        is NbtValue.LongArray -> { writeInt(v.value.size); v.value.forEach { writeLong(it) } }
    }

    /** How much one file may unpack to unless the caller says otherwise. The largest `level.dat` seen of a modded world is under one megabyte. */
    const val MAX_BYTES: Long = 16L * 1024 * 1024

    /** How deep tags may be nested, which is where the game stops as well. */
    const val MAX_DEPTH: Int = 512

    private const val FIRST = 1024

    /** How many times its bytes a tree may take in memory, and what its parts take there. */
    private const val ROOM = 4L
    private const val COMPOUND_TAKES = 96
    private const val ENTRY_TAKES = 96
    private const val ITEM_TAKES = 32

    const val TYPE_END        = 0
    const val TYPE_BYTE       = 1
    const val TYPE_SHORT      = 2
    const val TYPE_INT        = 3
    const val TYPE_LONG       = 4
    const val TYPE_FLOAT      = 5
    const val TYPE_DOUBLE     = 6
    const val TYPE_BYTE_ARRAY = 7
    const val TYPE_STRING     = 8
    const val TYPE_LIST       = 9
    const val TYPE_COMPOUND   = 10
    const val TYPE_INT_ARRAY  = 11
    const val TYPE_LONG_ARRAY = 12
}
/** What a file holds: one compound, and the name it carries, usually empty. */
data class RootCompound(val name: String, val value: NbtCompound)

/** Tags by name, in the order the file has them. The getters answer null for a tag that is absent or of another type. */
data class NbtCompound(val entries: Map<String, NbtValue>) {

    operator fun get(name: String): NbtValue? = entries[name]

    fun int(name: String): Int? = (entries[name] as? NbtValue.Int)?.value
    fun long(name: String): Long? = (entries[name] as? NbtValue.Long)?.value
    fun string(name: String): String? = (entries[name] as? NbtValue.String)?.value
    fun byte(name: String): Byte? = (entries[name] as? NbtValue.Byte)?.value
    fun compound(name: String): NbtCompound? = (entries[name] as? NbtValue.Compound)?.value
    fun list(name: String): NbtValue.List? = entries[name] as? NbtValue.List
    fun byteArray(name: String): ByteArray? = (entries[name] as? NbtValue.ByteArray)?.value
}

/** One tag. [typeId] is its number in the format. */
sealed class NbtValue {
    abstract val typeId: kotlin.Int

    data class Byte(val value: kotlin.Byte) : NbtValue()          { override val typeId = Nbt.TYPE_BYTE }
    data class Short(val value: kotlin.Short) : NbtValue()        { override val typeId = Nbt.TYPE_SHORT }
    data class Int(val value: kotlin.Int) : NbtValue()            { override val typeId = Nbt.TYPE_INT }
    data class Long(val value: kotlin.Long) : NbtValue()          { override val typeId = Nbt.TYPE_LONG }
    data class Float(val value: kotlin.Float) : NbtValue()        { override val typeId = Nbt.TYPE_FLOAT }
    data class Double(val value: kotlin.Double) : NbtValue()      { override val typeId = Nbt.TYPE_DOUBLE }
    data class ByteArray(val value: kotlin.ByteArray) : NbtValue() {
        override val typeId = Nbt.TYPE_BYTE_ARRAY
        override fun equals(other: Any?): Boolean =
            this === other || (other is ByteArray && value.contentEquals(other.value))
        override fun hashCode(): kotlin.Int = value.contentHashCode()
    }
    data class String(val value: kotlin.String) : NbtValue()      { override val typeId = Nbt.TYPE_STRING }
    /** [elementType] is the type of [items], which an empty list has as well. */
    data class List(val elementType: kotlin.Int, val items: kotlin.collections.List<NbtValue>) : NbtValue() {
        override val typeId = Nbt.TYPE_LIST
    }
    data class Compound(val value: NbtCompound) : NbtValue()      { override val typeId = Nbt.TYPE_COMPOUND }
    data class IntArray(val value: kotlin.IntArray) : NbtValue() {
        override val typeId = Nbt.TYPE_INT_ARRAY
        override fun equals(other: Any?): Boolean =
            this === other || (other is IntArray && value.contentEquals(other.value))
        override fun hashCode(): kotlin.Int = value.contentHashCode()
    }
    data class LongArray(val value: kotlin.LongArray) : NbtValue() {
        override val typeId = Nbt.TYPE_LONG_ARRAY
        override fun equals(other: Any?): Boolean =
            this === other || (other is LongArray && value.contentEquals(other.value))
        override fun hashCode(): kotlin.Int = value.contentHashCode()
    }
}

/** The bytes are not the tag format, or are more of it than was allowed. */
class NbtException(message: String, cause: Throwable? = null) : IOException(message, cause)
