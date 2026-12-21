package ve.cobrolab.app;

/** CuadraYA supplied brand palette; accessible derived tones for contrast. */
final class AppPalette {
    private AppPalette(){}
    static final int INK=0xff162235, MUTED=0xff526071, BRAND=0xff1b365d,
        BG=0xfff3f1ec, PAPER=0xfffaf9f5, LINE=0xffd5d8db, SECONDARY=0xffe7e9e9,
        ACCENT=0xffd99b26, NOTICE=MUTED, MATCH=0xff3b6e52, DIFFERENT=0xffc85a32,
        DISABLED=0xffe5e3de, DISABLED_INK=0xff666d75, SMS_SURFACE=0xfff6e5bb;
    static final int DUPLICATE_RED=0xffb42318, DUPLICATE_SURFACE=0xffffefed;
    // Keep official colors for the surfaces and semantic accents; on dark
    // navy use their lighter tints for readable status labels.
    static final int RESULT_MUTED=0xffd7e1eb, RESULT_LINE=0xff536983,
        RESULT_MATCH=0xffb7d9c4, RESULT_DIFFERENT=0xffffc2aa, RESULT_UNCERTAIN=RESULT_MUTED;
}
