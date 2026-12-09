package org.jenkinsci.plugins.prometheus.collectors.builds;

import hudson.model.Cause;
import hudson.model.Job;
import hudson.model.Result;
import hudson.model.Run;
import hudson.triggers.SCMTrigger;
import hudson.triggers.TimerTrigger;
import org.apache.commons.lang.StringUtils;
import org.jenkinsci.plugins.prometheus.config.PrometheusConfiguration;
import org.jenkinsci.plugins.prometheus.util.Runs;

import java.util.Arrays;
import java.util.stream.Collectors;

/*
 * Static class that defines what labels should be added to a metric.
 */
public class JobLabel {
    private static final String TRIGGER_LABEL = "trigger";
    private static final String NOT_AVAILABLE = "NA";
    private static final String UNDEFINED = "UNDEFINED";

    /*
     * Returns the base label names based of the Prometheus configuration
     * @return an array of label names
     */
    public static String[] getBaseLabelNames(){
        String jobAttribute = PrometheusConfiguration.get().getJobAttributeName();

        return new String[]{jobAttribute, "repo", "buildable"};
    }

    /*
     * Returns job specific label names which appends build parameters and status
     * as a possible label.
     * @return array of label names with appropriate labels based off the prometheus config.
     */
    public static String[] getJobLabelNames(){
        String[] labelNameArray = getBaseLabelNames();
        if (PrometheusConfiguration.get().isAppendParamLabel()) {
            labelNameArray = Arrays.copyOf(labelNameArray, labelNameArray.length + 1);
            labelNameArray[labelNameArray.length - 1] = "parameters";
        }
        if (PrometheusConfiguration.get().isAppendStatusLabel()) {
            labelNameArray = Arrays.copyOf(labelNameArray, labelNameArray.length + 1);
            labelNameArray[labelNameArray.length - 1] = "status";
        }

        String[] buildParameterNamesAsArray = PrometheusConfiguration.get().getLabeledBuildParameterNamesAsArray();
        for (String buildParam : buildParameterNamesAsArray) {
            labelNameArray = Arrays.copyOf(labelNameArray, labelNameArray.length + 1);
            labelNameArray[labelNameArray.length - 1] = buildParam.trim();
        }
        return labelNameArray;
    }

    /*
     * Gets the base label values of a job. Common fields between all the metric label values.
     * @return array of base labels.
     */
    public static String[] getBaseLabelValues(Job<?, ?> job) {
        // Add this to the repo as well, so I can group by GitHub Repository
        String repoName = StringUtils.substringBetween(job.getFullName(), "/");
        if (repoName == null) {
            repoName = NOT_AVAILABLE;
        }
        return new String[]{ job.getFullName(), repoName, String.valueOf(job.isBuildable()) };
    }

    /*
     * Gets label values specific to job centric metrics.
     * @return array of label values for a job.
     */
    public static String[] getJobLabelValues(Job<?, ?> job, Run<?, ?> run) {
        boolean isAppendParamLabel = PrometheusConfiguration.get().isAppendParamLabel();
        boolean isAppendStatusLabel = PrometheusConfiguration.get().isAppendStatusLabel();
        String[] buildParameterNamesAsArray = PrometheusConfiguration.get().getLabeledBuildParameterNamesAsArray();

        Result runResult = run.getResult();
        String[] labelValueArray = getBaseLabelValues(job);
        if (isAppendParamLabel) {
            String params = Runs.getBuildParameters(run).entrySet().stream().map(e -> e.getKey() + "=" + e.getValue())
                    .collect(Collectors.joining(";"));
            labelValueArray = Arrays.copyOf(labelValueArray, labelValueArray.length + 1);
            labelValueArray[labelValueArray.length - 1] = params;
        }
        if (isAppendStatusLabel) {
            String resultString = UNDEFINED;
            if (runResult != null) {
                resultString = runResult.toString();
            }
            labelValueArray = Arrays.copyOf(labelValueArray, labelValueArray.length + 1);
            labelValueArray[labelValueArray.length - 1] = run.isBuilding() ? "RUNNING" : resultString;
        }

        for (String configBuildParam : buildParameterNamesAsArray) {
            labelValueArray = Arrays.copyOf(labelValueArray, labelValueArray.length + 1);
            String paramValue = UNDEFINED;
            Object paramInBuild = Runs.getBuildParameters(run).get(configBuildParam);
            if (paramInBuild != null) {
                paramValue = String.valueOf(paramInBuild);
            }
            labelValueArray[labelValueArray.length - 1] = paramValue;
        }
        return labelValueArray;
    }

    public static String[] getPerBuildLabelNames(String[] jobLabelNames) {
        return appendPerBuildLabels(jobLabelNames, "number", TRIGGER_LABEL, includesTriggerLabel());
    }

    public static String[] getPerBuildLabelValues(String[] jobLabelValues, Run<?, ?> run) {
        boolean includeTrigger = includesTriggerLabel();
        return appendPerBuildLabels(jobLabelValues, String.valueOf(run.getNumber()),
                includeTrigger ? getTrigger(run) : null, includeTrigger);
    }

    private static String[] appendPerBuildLabels(String[] jobLabels, String number, String trigger,
                                                  boolean includeTrigger) {
        String[] labels = Arrays.copyOf(jobLabels, jobLabels.length + (includeTrigger ? 2 : 1));
        labels[jobLabels.length] = number;
        if (includeTrigger) {
            labels[jobLabels.length + 1] = trigger;
        }
        return labels;
    }

    private static boolean includesTriggerLabel() {
        PrometheusConfiguration config = PrometheusConfiguration.get();
        return config.isAppendTriggerLabel()
                && !TRIGGER_LABEL.equals(config.getJobAttributeName())
                && Arrays.stream(config.getLabeledBuildParameterNamesAsArray())
                        .map(String::trim)
                        .noneMatch(TRIGGER_LABEL::equals);
    }

    private static String getTrigger(Run<?, ?> run) {
        var causes = run.getCauses();
        if (causes.isEmpty()) {
            return "other";
        }
        Cause cause = causes.get(0);
        if (cause instanceof Cause.UserIdCause) {
            return "user";
        }
        if (cause instanceof TimerTrigger.TimerTriggerCause) {
            return "timer";
        }
        if (cause instanceof SCMTrigger.SCMTriggerCause) {
            return "scm";
        }
        if (cause instanceof Cause.UpstreamCause) {
            return "upstream";
        }
        return "other";
    }
}
