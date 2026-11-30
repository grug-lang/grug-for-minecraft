package paulscode.sound;

public class SoundSystemLogger {
    public void message(String string, int i) {
        String var4 = "";

        for (int var5 = 0; var5 < i; var5++) {
            var4 = var4 + "    ";
        }

        String var3 = var4 + string;
        System.out.println(var3);
    }

    public void importantMessage(String string, int i) {
        String var4 = "";

        for (int var5 = 0; var5 < i; var5++) {
            var4 = var4 + "    ";
        }

        String var3 = var4 + string;
        System.out.println(var3);
    }

    public boolean errorCheck(boolean bl, String string, String string2, int i) {
        if (bl) {
            this.errorMessage(string, string2, i);
        }

        return bl;
    }

    public void errorMessage(String string, String string2, int i) {
        String var6 = "";

        for (int var7 = 0; var7 < i; var7++) {
            var6 = var6 + "    ";
        }

        String var4 = var6 + "Error in class '" + string + "'";
        String var5 = "    " + var6 + string2;
        System.out.println(var4);
        System.out.println(var5);
    }

    public void printStackTrace(Exception exception, int i) {
        this.printExceptionMessage(exception, i);
        this.importantMessage("STACK TRACE:", i);
        if (exception != null) {
            StackTraceElement[] var3 = exception.getStackTrace();
            if (var3 != null) {
                for (int var5 = 0; var5 < var3.length; var5++) {
                    StackTraceElement var4 = var3[var5];
                    if (var4 != null) {
                        this.message(var4.toString(), i + 1);
                    }
                }
            }
        }
    }

    public void printExceptionMessage(Exception exception, int i) {
        this.importantMessage("ERROR MESSAGE:", i);
        if (exception.getMessage() == null) {
            this.message("(none)", i + 1);
        } else {
            this.message(exception.getMessage(), i + 1);
        }
    }
}
