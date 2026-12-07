package com.sentinelden.sentinelctl;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;

import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.gradle.process.ExecOperations;
import org.gradle.process.ExecResult;

/**
 * Runs sentinelctl on the app and fails the build on findings at the threshold,
 * a failing policy or a missing protection. The reports are written either way.
 */
public abstract class SentinelctlAuditTask extends DefaultTask {
    @Optional @InputFile @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getBinary();

    @Input
    public abstract Property<String> getVariant();

    @Input
    public abstract Property<String> getSeverityThreshold();

    @Optional @Input
    public abstract Property<String> getPolicy();

    @Optional @InputFile @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getBaseline();

    @Optional @Input
    public abstract Property<String> getBaselineKey();

    @InputFiles @PathSensitive(PathSensitivity.NONE)
    public abstract ConfigurableFileCollection getRulePacks();

    @Input
    public abstract ListProperty<String> getRulePackKeys();

    @Optional @InputFile @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getNotes();

    @Input
    public abstract ListProperty<String> getRequireProtections();

    @Input
    public abstract Property<Boolean> getFailOnGate();

    @Input
    public abstract Property<String> getExecutable();

    /** build/outputs, where the Android build writes its bundles and APKs. */
    @Internal
    public abstract DirectoryProperty getSearchRoot();

    @OutputDirectory
    public abstract DirectoryProperty getOutputDir();

    @Inject
    protected abstract ExecOperations getExecOperations();

    @TaskAction
    public void audit() {
        String threshold = getSeverityThreshold().get();
        Sentinelctl.requireOneOf("severityThreshold", threshold, Sentinelctl.SEVERITIES);
        List<String> required = getRequireProtections().get();
        for (String protection : required) {
            Sentinelctl.requireOneOf("requireProtections", protection, Sentinelctl.PROTECTIONS);
        }
        String policy = getPolicy().getOrNull();
        if (Sentinelctl.present(policy) && !Sentinelctl.POLICY_PRESETS.contains(policy) && !new File(policy).isFile()) {
            throw new GradleException("sentinelctl.policy must be standard, strict or an existing JSON file, not '" + policy + "'.");
        }

        File binary = resolveBinary();
        File outputDir = getOutputDir().get().getAsFile();
        String executable = getExecutable().get();
        List<String> failed = new ArrayList<>();

        int auditExit = run("audit", Sentinelctl.auditCommand(executable, binary, outputDir, threshold, policy,
                fileOrNull(getBaseline()), getBaselineKey().getOrNull(), getRulePacks().getFiles(),
                getRulePackKeys().get(), fileOrNull(getNotes())), null);
        if (Sentinelctl.outcome(auditExit) == Sentinelctl.Outcome.GATE_FAILED) {
            failed.add("findings at " + threshold + " or above, or a failing policy");
        }

        // The protections gate runs even when the audit gate failed, as in the
        // GitHub Action: a failing gate is still a report worth reading.
        if (!required.isEmpty()) {
            File report = new File(outputDir, Sentinelctl.PROTECTIONS_REPORT);
            int exit = run("protections", Sentinelctl.protectionsCommand(executable, binary, required), report);
            if (Sentinelctl.outcome(exit) == Sentinelctl.Outcome.GATE_FAILED) {
                failed.add("a required protection is missing (" + report + ")");
            }
        }

        getLogger().lifecycle("sentinelctl: reports are in {}", outputDir);
        if (!failed.isEmpty()) {
            String message = "sentinelctl gate failed: " + String.join("; ", failed) + ".";
            if (getFailOnGate().get()) throw new GradleException(message);
            getLogger().warn(message);
        }
    }

    private File resolveBinary() {
        if (getBinary().isPresent()) return getBinary().get().getAsFile();
        String variant = getVariant().get();
        File outputs = getSearchRoot().get().getAsFile();
        File found = Sentinelctl.newest(new File(outputs, "bundle/" + variant), ".aab");
        if (found == null) found = Sentinelctl.newest(new File(outputs, "apk/" + variant), ".apk");
        if (found == null) {
            throw new GradleException("sentinelctl: no .aab or .apk for the '" + variant + "' variant under " + outputs
                    + ". Build it first (./gradlew bundle" + Sentinelctl.capitalize(variant)
                    + " sentinelctlAudit), or set sentinelctl.binary.");
        }
        return found;
    }

    /** Runs one sentinelctl command and returns its exit value; stops the build if it could not run. */
    private int run(String name, List<String> cmd, File report) {
        getLogger().lifecycle("$ {}", String.join(" ", cmd));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ExecResult result;
        try {
            result = getExecOperations().exec(spec -> {
                spec.commandLine(cmd);
                spec.setIgnoreExitValue(true);
                spec.setStandardOutput(output);
                spec.setErrorOutput(output);
            });
        } catch (RuntimeException e) {
            // With the exit value ignored, the only failure left is a process that never started.
            throw new GradleException("sentinelctl was not found at '" + cmd.get(0) + "'. " + Sentinelctl.INSTALL_HINT, e);
        }
        String text = output.toString(StandardCharsets.UTF_8);
        if (!text.isEmpty()) getLogger().lifecycle(text.stripTrailing());
        if (report != null) {
            try {
                Files.writeString(report.toPath(), text);
            } catch (IOException e) {
                throw new GradleException("sentinelctl: could not write " + report, e);
            }
        }
        int exit = result.getExitValue();
        if (Sentinelctl.outcome(exit) == Sentinelctl.Outcome.ERROR) {
            throw new GradleException("sentinelctl " + name + " could not run (exit " + exit + "). See the output above.");
        }
        return exit;
    }

    private static File fileOrNull(RegularFileProperty property) {
        return property.isPresent() ? property.get().getAsFile() : null;
    }
}
