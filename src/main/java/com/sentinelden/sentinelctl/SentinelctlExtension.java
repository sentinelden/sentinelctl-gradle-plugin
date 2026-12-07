package com.sentinelden.sentinelctl;

import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;

/** The {@code sentinelctl { }} block. */
public abstract class SentinelctlExtension {
    /** The .aab or .apk to audit. Unset: the variant's newest bundle, else its APK. */
    public abstract RegularFileProperty getBinary();

    /** The Android variant whose output is audited when binary is unset. Default: release. */
    public abstract Property<String> getVariant();

    /** Fail at this severity or above: critical, high, medium, low, info. Default: high. */
    public abstract Property<String> getSeverityThreshold();

    /** standard, strict, or the path of a policy JSON file. */
    public abstract Property<String> getPolicy();

    /** Gate only on findings new since this baseline. */
    public abstract RegularFileProperty getBaseline();

    /** Base64 Ed25519 key the baseline must be signed with. */
    public abstract Property<String> getBaselineKey();

    /** Rule packs exported from Studio. */
    public abstract ConfigurableFileCollection getRulePacks();

    /** Keys a rule pack must be signed with; with one set, any other pack is refused. */
    public abstract ListProperty<String> getRulePackKeys();

    /** Notes exported from Studio's Research workbench. */
    public abstract RegularFileProperty getNotes();

    /** Protections the build must have, such as anti-debug or runtime-guard. */
    public abstract ListProperty<String> getRequireProtections();

    /** Fail the build when a gate fails. Default: true. */
    public abstract Property<Boolean> getFailOnGate();

    /** The sentinelctl executable. Default: sentinelctl on PATH. */
    public abstract Property<String> getExecutable();

    /** Where the reports go. Default: build/sentinel-reports. */
    public abstract DirectoryProperty getOutputDir();
}
