package com.sentinelden.sentinelctl;

import java.util.Collections;

import org.gradle.api.Plugin;
import org.gradle.api.Project;

/** Adds the sentinelctl { } block and the sentinelctlAudit task. */
public class SentinelctlPlugin implements Plugin<Project> {
    @Override
    public void apply(Project project) {
        SentinelctlExtension ext = project.getExtensions().create("sentinelctl", SentinelctlExtension.class);
        ext.getVariant().convention("release");
        ext.getSeverityThreshold().convention("high");
        ext.getFailOnGate().convention(true);
        ext.getExecutable().convention("sentinelctl");
        ext.getRequireProtections().convention(Collections.emptyList());
        ext.getRulePackKeys().convention(Collections.emptyList());
        ext.getOutputDir().convention(project.getLayout().getBuildDirectory().dir("sentinel-reports"));

        project.getTasks().register("sentinelctlAudit", SentinelctlAuditTask.class, task -> {
            task.setGroup("verification");
            task.setDescription("Audits the app with sentinelctl and fails on findings at the threshold or a failed gate.");
            task.getBinary().set(ext.getBinary());
            task.getVariant().set(ext.getVariant());
            task.getSeverityThreshold().set(ext.getSeverityThreshold());
            task.getPolicy().set(ext.getPolicy());
            task.getBaseline().set(ext.getBaseline());
            task.getBaselineKey().set(ext.getBaselineKey());
            task.getRulePacks().from(ext.getRulePacks());
            task.getRulePackKeys().set(ext.getRulePackKeys());
            task.getNotes().set(ext.getNotes());
            task.getRequireProtections().set(ext.getRequireProtections());
            task.getFailOnGate().set(ext.getFailOnGate());
            task.getExecutable().set(ext.getExecutable());
            task.getOutputDir().set(ext.getOutputDir());
            task.getSearchRoot().set(project.getLayout().getBuildDirectory().dir("outputs"));
            // A security gate runs every time it is asked for, never "up to date".
            task.getOutputs().upToDateWhen(t -> false);
            // When the same invocation also builds the app, audit after the build.
            task.mustRunAfter(project.getTasks().matching(t ->
                    t.getName().startsWith("bundle") || t.getName().startsWith("assemble")));
        });
    }
}
