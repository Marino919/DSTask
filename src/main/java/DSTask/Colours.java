package DSTask;

public class Colours {
    static final String ESC = "\u001B[";
    static final String RESET = ESC + "0m";
    static final String BOLD = ESC + "1m";
    static final String ITALIC = ESC + "3m";

    static final String BLACK = ESC + "30m";
    static final String RED = ESC + "31m";
    static final String GREEN = ESC + "32m";
    static final String YELLOW = ESC + "33m";
    static final String BLUE = ESC + "34m";
    static final String MAGENTA = ESC + "35m";
    static final String CYAN = ESC + "36m";
    static final String WHITE = ESC + "37m";
    static final String DEFAULT = ESC + "39m";

    static String rgb(int r, int g, int b) { return ESC + "38;2;" + r + ";" + g + ";" + b + "m"; }

    static final String beginTag = GREEN;
    static final String todayTag = MAGENTA;
    static final String endTag = rgb(193, 18, 31);
    static final String ongoingTag = rgb(126, 108, 108);
    static final String date = rgb(253, 240, 213);
    static final String name = rgb(102, 155, 188);
}
