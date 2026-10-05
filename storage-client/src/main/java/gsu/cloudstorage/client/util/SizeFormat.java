package gsu.cloudstorage.client.util;

import java.util.Locale;

public final class SizeFormat {

    private static final String[] UNITS = {"Б", "КБ", "МБ", "ГБ", "ТБ"};

    private SizeFormat() {
    }

    /** 1536 → "1.5 КБ", 512 → "512 Б". */
    public static String format(long bytes) {
        if (bytes < 1024) {
            return bytes + " " + UNITS[0];
        }
        double value = bytes;
        int unit = 0;
        while (value >= 1024 && unit < UNITS.length - 1) {
            value /= 1024;
            unit++;
        }
        return String.format(Locale.ROOT, "%.1f %s", value, UNITS[unit]);
    }
}