import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;

/**
 * Packs the shell into a build's output: copies the files named in packaged-files.txt plus everything under vendor/
 * to META-INF/resources/shell/, and writes META-INF/mantle/shell-version, a content hash of exactly those files (names and
 * bytes, in name order). The shell is served under /shell/<version>/ and kept a year by the browser, so a changed
 * file must be a new version. Usage: java pack/PackShell.java <shell dir> <output dir>
 */
public final class PackShell {

    private static final int VERSION_LENGTH = 12;

    private PackShell() {}

    public static void main(String[] args) throws Exception {
        Path shell = Path.of(args[0]);
        Path output = Path.of(args[1]);
        List<String> names = packagedNames(shell);
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        for (String name : names) {
            byte[] content = Files.readAllBytes(shell.resolve(name));
            digest.update(name.getBytes(StandardCharsets.UTF_8));
            digest.update(content);
            Path target = output.resolve("META-INF/resources/shell").resolve(name);
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        }
        Path version = output.resolve("META-INF/mantle/shell-version");
        Files.createDirectories(version.getParent());
        Files.writeString(version, HexFormat.of().formatHex(digest.digest()).substring(0, VERSION_LENGTH));
    }

    private static List<String> packagedNames(Path shell) throws IOException {
        List<String> names = new ArrayList<>(Files.readAllLines(shell.resolve("packaged-files.txt")).stream()
                .map(String::strip).filter(line -> !line.isEmpty()).toList());
        try (Stream<Path> vendor = Files.walk(shell.resolve("vendor"))) {
            vendor.filter(Files::isRegularFile)
                    .map(file -> shell.relativize(file).toString().replace('\\', '/')).forEach(names::add);
        }
        return names.stream().sorted().toList();
    }
}
