package com.sentinelden.sentinelctl;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.gradle.api.GradleException;

/**
 * Everything the task does that does not need Gradle's runtime: the command
 * lines, what each exit code means, and finding the app the Android build made.
 */
final class Sentinelctl {
    static final List<String> SEVERITIES = List.of("critical", "high", "medium", "low", "info");
    static final List<String> POLICY_PRESETS = List.of("standard", "strict");
    static final List<String> PROTECTIONS = List.of("jailbreak-detection", "anti-debug", "hook-detection",
            "tamper-detection", "certificate-pinning", "attestation", "runtime-guard");

    // The same file names as the GitHub Action and the fastlane plugin.
    static final String SARIF = "sentinel-report.sarif";
    static final String SBOM = "sentinel-sbom.cyclonedx.json";
    static final String JSON = "sentinel-report.json";
    static final String MARKDOWN = "sentinel-report.md";
    static final String PROTECTIONS_REPORT = "sentinel-protections.txt";

    static final String INSTALL_HINT = "Install sentinelctl first: `brew install sentinelden/tap/sentinelctl` on macOS, "
            + "or the Linux build from https://github.com/sentinelden/sentinelctl-action/releases. "
            + "Or point sentinelctl.executable at it.";

    enum Outcome { PASSED, GATE_FAILED, ERROR }

    private Sentinelctl() {}

    /** 0 passes, 2 is a gate that failed, anything else is an error such as bad input. */
    static Outcome outcome(int exitValue) {
        if (exitValue == 0) return Outcome.PASSED;
        if (exitValue == 2) return Outcome.GATE_FAILED;
        return Outcome.ERROR;
    }

    static List<String> auditCommand(String executable, File binary, File outputDir, String threshold,
                                     String policy, File baseline, String baselineKey,
                                     Iterable<File> rulePacks, List<String> rulePackKeys, File notes) {
        List<String> cmd = new ArrayList<>(Arrays.asList(executable, "audit", binary.getPath(),
                "--min", threshold,
                "--sarif", new File(outputDir, SARIF).getPath(),
                "--sbom", new File(outputDir, SBOM).getPath(),
                "--json", new File(outputDir, JSON).getPath(),
                "--markdown", new File(outputDir, MARKDOWN).getPath()));
        if (present(policy)) cmd.addAll(List.of("--policy", policy));
        if (baseline != null) cmd.addAll(List.of("--baseline", baseline.getPath()));
        if (present(baselineKey)) cmd.addAll(List.of("--baseline-key", baselineKey));
        for (File pack : rulePacks) cmd.addAll(List.of("--rules", pack.getPath()));
        for (String key : rulePackKeys) {
            if (present(key)) cmd.addAll(List.of("--rules-key", key.trim()));
        }
        if (notes != null) cmd.addAll(List.of("--notes", notes.getPath()));
        return cmd;
    }

    static List<String> protectionsCommand(String executable, File binary, List<String> required) {
        return List.of(executable, "protections", binary.getPath(), "--require", String.join(",", required));
    }

    /** The most recently written file with this extension in dir, or null. */
    static File newest(File dir, String extension) {
        File[] files = dir.listFiles((d, name) -> name.endsWith(extension));
        if (files == null) return null;
        File best = null;
        for (File f : files) {
            if (f.isFile() && (best == null || f.lastModified() > best.lastModified())) best = f;
        }
        return best;
    }

    static void requireOneOf(String option, String value, List<String> allowed) {
        if (!allowed.contains(value)) {
            throw new GradleException("sentinelctl." + option + " must be one of " + String.join(", ", allowed)
                    + ", not '" + value + "'.");
        }
    }

    static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static boolean present(String s) {
        return s != null && !s.trim().isEmpty();
    }
}
