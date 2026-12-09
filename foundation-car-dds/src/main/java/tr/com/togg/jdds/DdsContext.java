package tr.com.togg.jdds;

import java.util.function.Consumer;

/** JNI names are part of the TOGG Android runtime ABI. */
public final class DdsContext {
    static { System.loadLibrary("jdds_arm64-v8a"); }
    private DdsContext() {}
    public static native long createDdsJavaContext();
    public static native long openDdsJsonReader(long context, String topic, Consumer<String> callback);
    public static native void destroyDdsJsonReader(long context, long reader);
    public static native void destroyDdsJavaContext(long context);
}
