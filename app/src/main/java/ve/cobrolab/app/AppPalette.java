package ve.cobrolab.app;

/** Shared visual identity for the regular screens and the dark comparison panel. */
final class AppPalette {
    private AppPalette(){}
    static final int INK=0xff29232a, MUTED=0xff655c62, BRAND=0xff37263f,
        BG=0xfff5efe5, PAPER=0xfffffdf8, LINE=0xffd9cfc5, SECONDARY=0xfff0e5d7,
        ACCENT=0xff8b758e, NOTICE=MUTED, MATCH=0xff326246, DIFFERENT=0xffa13739,
        DISABLED=0xffe6dfd5, DISABLED_INK=0xff80776c;
    // The result uses the same aubergine as the primary controls and the same
    // warm ivory as the regular surface. Green/red are reserved for match status.
    static final int RESULT_MUTED=0xffe2d5dd, RESULT_LINE=0xff69566e,
        RESULT_MATCH=0xffb5d7ba, RESULT_DIFFERENT=0xfff2bdbd, RESULT_UNCERTAIN=RESULT_MUTED;
}
