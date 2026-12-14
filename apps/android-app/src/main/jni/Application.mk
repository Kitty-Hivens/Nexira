# arm64-v8a is what ships: the JDK and the LWJGL natives the game runs on are built for nothing else, and this
# shim calls into them. x86_64 is built beside it for one reason, that an emulator can run the application at
# all: Google publishes no Android emulator for a Linux arm64 host, so a machine checking that the launcher
# starts has to be an x86_64 one. Only the debug variant packages it (see the app's build file), so nothing
# published claims an ABI whose game cannot run.
APP_ABI      := arm64-v8a x86_64
APP_PLATFORM := android-31
