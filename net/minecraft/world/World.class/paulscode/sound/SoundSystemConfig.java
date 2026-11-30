package paulscode.sound;

import java.lang.reflect.InvocationTargetException;
import java.util.LinkedList;
import java.util.ListIterator;

public class SoundSystemConfig {
    public static final Object THREAD_SYNC = new Object();
    public static final int TYPE_NORMAL = 0;
    public static final int TYPE_STREAMING = 1;
    public static final int ATTENUATION_NONE = 0;
    public static final int ATTENUATION_ROLLOFF = 1;
    public static final int ATTENUATION_LINEAR = 2;
    public static final String EXTENSION_MIDI = ".*[mM][iI][dD][iI]?$";
    public static final String PREFIX_URL = "^[hH][tT][tT][pP]://.*";
    private static SoundSystemLogger logger = null;
    private static LinkedList libraries;
    private static LinkedList codecs = null;
    private static int numberNormalChannels = 28;
    private static int numberStreamingChannels = 4;
    private static float masterGain = 1.0F;
    private static int defaultAttenuationModel = 1;
    private static float defaultRolloffFactor = 0.03F;
    private static float defaultFadeDistance = 1000.0F;
    private static String soundFilesPackage = "Sounds/";
    private static int streamingBufferSize = 131072;
    private static int numberStreamingBuffers = 3;
    private static int maxFileSize = 268435456;
    private static int fileChunkSize = 1048576;
    private static boolean midiCodec = false;

    public static void addLibrary(Class class_) {
        if (class_ == null) {
            throw new SoundSystemException("Parameter null in method 'addLibrary'", 2);
        } else if (!Library.class.isAssignableFrom(class_)) {
            throw new SoundSystemException(
                    "The specified class does not extend class 'Library' in method 'addLibrary'");
        } else {
            if (libraries == null) {
                libraries = new LinkedList();
            }

            if (!libraries.contains(class_)) {
                libraries.add(class_);
            }
        }
    }

    public static void removeLibrary(Class class_) {
        if (libraries != null && class_ != null) {
            libraries.remove(class_);
        }
    }

    public static LinkedList getLibraries() {
        return libraries;
    }

    public static boolean libraryCompatible(Class class_) {
        if (class_ == null) {
            errorMessage("Parameter 'libraryClass' null in method'librayCompatible'");
            return false;
        } else if (!Library.class.isAssignableFrom(class_)) {
            errorMessage(
                    "The specified class does not extend class 'Library' in method"
                            + " 'libraryCompatible'");
            return false;
        } else {
            Object var1 = runMethod(class_, "libraryCompatible", new Class[0], new Object[0]);
            if (var1 == null) {
                errorMessage(
                        "Method 'Library.libraryCompatible' returned 'null' in method"
                                + " 'libraryCompatible'");
                return false;
            } else {
                return (Boolean) var1;
            }
        }
    }

    public static String getLibraryTitle(Class class_) {
        if (class_ == null) {
            errorMessage("Parameter 'libraryClass' null in method'getLibrayTitle'");
            return null;
        } else if (!Library.class.isAssignableFrom(class_)) {
            errorMessage(
                    "The specified class does not extend class 'Library' in method"
                            + " 'getLibraryTitle'");
            return null;
        } else {
            Object var1 = runMethod(class_, "getTitle", new Class[0], new Object[0]);
            if (var1 == null) {
                errorMessage(
                        "Method 'Library.getTitle' returned 'null' in method 'getLibraryTitle'");
                return null;
            } else {
                return (String) var1;
            }
        }
    }

    public static String getLibraryDescription(Class class_) {
        if (class_ == null) {
            errorMessage("Parameter 'libraryClass' null in method'getLibrayDescription'");
            return null;
        } else if (!Library.class.isAssignableFrom(class_)) {
            errorMessage(
                    "The specified class does not extend class 'Library' in method"
                            + " 'getLibraryDescription'");
            return null;
        } else {
            Object var1 = runMethod(class_, "getDescription", new Class[0], new Object[0]);
            if (var1 == null) {
                errorMessage(
                        "Method 'Library.getDescription' returned 'null' in method"
                                + " 'getLibraryDescription'");
                return null;
            } else {
                return (String) var1;
            }
        }
    }

    public static void setLogger(SoundSystemLogger soundSystemLogger) {
        logger = soundSystemLogger;
    }

    public static SoundSystemLogger getLogger() {
        return logger;
    }

    public static synchronized void setNumberNormalChannels(int i) {
        numberNormalChannels = i;
    }

    public static synchronized int getNumberNormalChannels() {
        return numberNormalChannels;
    }

    public static synchronized void setNumberStreamingChannels(int i) {
        numberStreamingChannels = i;
    }

    public static synchronized int getNumberStreamingChannels() {
        return numberStreamingChannels;
    }

    public static synchronized void setMasterGain(float f) {
        masterGain = f;
    }

    public static synchronized float getMasterGain() {
        return masterGain;
    }

    public static synchronized void setDefaultAttenuation(int i) {
        defaultAttenuationModel = i;
    }

    public static synchronized int getDefaultAttenuation() {
        return defaultAttenuationModel;
    }

    public static synchronized void setDefaultRolloff(float f) {
        defaultRolloffFactor = f;
    }

    public static synchronized float getDefaultRolloff() {
        return defaultRolloffFactor;
    }

    public static synchronized void setDefaultFadeDistance(float f) {
        defaultFadeDistance = f;
    }

    public static synchronized float getDefaultFadeDistance() {
        return defaultFadeDistance;
    }

    public static synchronized void setSoundFilesPackage(String string) {
        soundFilesPackage = string;
    }

    public static synchronized String getSoundFilesPackage() {
        return soundFilesPackage;
    }

    public static synchronized void setStreamingBufferSize(int i) {
        streamingBufferSize = i;
    }

    public static synchronized int getStreamingBufferSize() {
        return streamingBufferSize;
    }

    public static synchronized void setNumberStreamingBuffers(int i) {
        numberStreamingBuffers = i;
    }

    public static synchronized int getNumberStreamingBuffers() {
        return numberStreamingBuffers;
    }

    public static synchronized void setMaxFileSize(int i) {
        maxFileSize = i;
    }

    public static synchronized int getMaxFileSize() {
        return maxFileSize;
    }

    public static synchronized void setFileChunkSize(int i) {
        fileChunkSize = i;
    }

    public static synchronized int getFileChunkSize() {
        return fileChunkSize;
    }

    public static synchronized void setCodec(String string, Class class_) {
        if (string == null) {
            throw new SoundSystemException("Parameter 'extension' null in method 'setCodec'.", 2);
        } else if (class_ == null) {
            throw new SoundSystemException("Parameter 'iCodecClass' null in method 'setCodec'.", 2);
        } else if (!ICodec.class.isAssignableFrom(class_)) {
            throw new SoundSystemException(
                    "The specified class does not implement interface 'ICodec' in method"
                            + " 'setCodec'",
                    3);
        } else {
            if (codecs == null) {
                codecs = new LinkedList();
            }

            ListIterator var2 = codecs.listIterator();

            while (var2.hasNext()) {
                SoundSystemConfig$Codec var3 = (SoundSystemConfig$Codec) var2.next();
                if (string.matches(var3.extensionRegX)) {
                    var2.remove();
                }
            }

            codecs.add(new SoundSystemConfig$Codec(string, class_));
            if (string.matches(".*[mM][iI][dD][iI]?$")) {
                midiCodec = true;
            }
        }
    }

    public static synchronized ICodec getCodec(String string) {
        if (codecs == null) {
            return null;
        } else {
            for (SoundSystemConfig$Codec var2 : codecs) {
                if (string.matches(var2.extensionRegX)) {
                    return var2.getInstance();
                }
            }

            return null;
        }
    }

    public static boolean midiCodec() {
        return midiCodec;
    }

    private static void errorMessage(String string) {
        if (logger != null) {
            logger.errorMessage("SoundSystemConfig", string, 0);
        }
    }

    private static Object runMethod(Class class_, String string, Class[] classs, Object[] objects) {
        Object var4 = null;

        try {
            var4 = class_.getMethod(string, classs);
        } catch (NoSuchMethodException var12) {
            errorMessage(
                    "NoSuchMethodException thrown when attempting to call method '"
                            + string
                            + "' in "
                            + "method 'runMethod'");
            return null;
        } catch (SecurityException var13) {
            errorMessage(
                    "Access denied when attempting to call method '"
                            + string
                            + "' in method 'runMethod'");
            return null;
        } catch (NullPointerException var14) {
            errorMessage(
                    "NullPointerException thrown when attempting to call method '"
                            + string
                            + "' in "
                            + "method 'runMethod'");
            return null;
        }

        if (var4 == null) {
            errorMessage(
                    "Method '"
                            + string
                            + "' not found for the class "
                            + "specified in method 'runMethod'");
            return null;
        } else {
            Object var5 = null;

            try {
                return var4.invoke(null, objects);
            } catch (IllegalAccessException var7) {
                errorMessage(
                        "IllegalAccessException thrown when attempting to invoke method '"
                                + string
                                + "' in "
                                + "method 'runMethod'");
                return null;
            } catch (IllegalArgumentException var8) {
                errorMessage(
                        "IllegalArgumentException thrown when attempting to invoke method '"
                                + string
                                + "' in "
                                + "method 'runMethod'");
                return null;
            } catch (InvocationTargetException var9) {
                errorMessage(
                        "InvocationTargetException thrown while attempting to invoke method"
                                + " 'Library.getTitle' in method 'getLibraryTitle'");
                return null;
            } catch (NullPointerException var10) {
                errorMessage(
                        "NullPointerException thrown when attempting to invoke method '"
                                + string
                                + "' in "
                                + "method 'runMethod'");
                return null;
            } catch (ExceptionInInitializerError var11) {
                errorMessage(
                        "ExceptionInInitializerError thrown when attempting to invoke method '"
                                + string
                                + "' in "
                                + "method 'runMethod'");
                return null;
            }
        }
    }
}
