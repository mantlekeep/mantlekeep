package dev.mantlekeep.portal.ui.shell;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A deployment's palette file may restyle IDENTITY (the {@code --brand-*} tokens) and nothing else. What
 * critical, warn, ok and unknown look like is the same in every brand: an operator moving between deployments
 * must not relearn the alarm colours, and a brand that could restyle them could paint a critical finding in the
 * colour of a healthy one. So a file that names the meaning scale, its old aliases, or a state class is refused
 * at start. Comments are ignored: a file may say what it must not do.
 */
final class BrandPalette {

    private static final Pattern COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);

    /** The meaning scale, its 0.2-0.4 aliases (tokens.css), a state modifier class, or a state-only class. */
    private static final Pattern MEANING = Pattern.compile(
            "--state-[\\w-]*"
                    + "|(?<![\\w-])--(?:ok|amber|fail|idle)(?![\\w-])"
                    + "|\\.[\\w-]+--(?:ok|warn|critical|unknown)(?![\\w-])"
                    + "|\\.(?:unreachable|degraded|interrupt)(?![\\w-])");

    private BrandPalette() {
    }

    /** Refuses a palette that reaches the meaning scale, naming the first thing it touched. */
    static void requireIdentityOnly(String css, String path) {
        Matcher touched = MEANING.matcher(COMMENT.matcher(css).replaceAll(""));
        if (touched.find()) {
            throw new IllegalArgumentException("mantlekeep.portal.shell.brand-css may restyle identity only (--brand-*), "
                    + "never what a state looks like: " + path + " names " + touched.group());
        }
    }
}
