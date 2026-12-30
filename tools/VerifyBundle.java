import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.jar.*;

class VerifyBundle {
    static void check(boolean ok, String message) {
        if (!ok) throw new IllegalStateException(message);
    }

    public static void main(String[] args) throws Exception {
        check(args.length == 1, "Usage: java tools/VerifyBundle.java path/to/product-release.aab");
        var required = new HashSet<>(List.of("BundleConfig.pb", "base/manifest/AndroidManifest.xml",
            "base/dex/classes.dex", "base/assets/index.html", "base/assets/licenses.json",
            "base/assets/viewer-licenses.json"));
        var models = List.of("miku.vrm", "rin.vrm", "len.vrm");
        for (var name : models) required.add("base/assets/models/" + name);
        var seen = new HashSet<String>();
        var certificates = new HashSet<String>();
        var sha = MessageDigest.getInstance("SHA-256");
        try (var jar = new JarFile(args[0], true)) {
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                String path = entry.getName();
                if (entry.isDirectory()) continue;
                check(seen.add(path), "Duplicate entry: " + path);
                check(!path.toLowerCase(Locale.ROOT).matches(".*(\\.(connection|jks|keystore|p12)|google-services\\.json)$"),
                    "Private file found: " + path);
                if (path.matches("(?i)META-INF/(MANIFEST\\.MF|[^/]+\\.(SF|RSA|DSA|EC))")) continue;
                if (required.remove(path)) check(entry.getSize() > 0, "Empty entry: " + path);
                // Reading to EOF triggers JAR signature verification, including digest checks.
                try (var input = jar.getInputStream(entry)) {
                    if (path.toLowerCase(Locale.ROOT).endsWith(".vrm")) {
                        String name = path.substring(path.lastIndexOf('/') + 1);
                        check(models.contains(name) && path.equals("base/assets/models/" + name), "Unexpected VRM: " + path);
                        var local = Path.of("apps/android/src/product/assets/models", name);
                        check(entry.getSize() == Files.size(local) &&
                            Arrays.equals(input.readAllBytes(), Files.readAllBytes(local)), "Model mismatch: " + name);
                    } else input.transferTo(OutputStream.nullOutputStream());
                }
                var signers = entry.getCodeSigners();
                check(signers != null && signers.length == 1, "Expected one signer: " + path);
                var cert = signers[0].getSignerCertPath().getCertificates().get(0);
                certificates.add(HexFormat.ofDelimiter(":").withUpperCase().formatHex(sha.digest(cert.getEncoded())));
            }
        }
        check(required.isEmpty(), "Missing entries: " + required);
        check(certificates.size() == 1, "Inconsistent signing certificates");
        System.out.println("Bundle verified. Compare upload certificate SHA-256 with Play Console:");
        System.out.println(certificates.iterator().next());
    }
}
