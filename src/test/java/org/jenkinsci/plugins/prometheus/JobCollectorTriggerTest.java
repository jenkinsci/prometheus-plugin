package org.jenkinsci.plugins.prometheus;

import hudson.model.CauseAction;
import hudson.model.Result;
import hudson.triggers.TimerTrigger;
import io.prometheus.client.Collector.MetricFamilySamples.Sample;
import org.jenkinsci.plugins.prometheus.config.PrometheusConfiguration;
import org.jenkinsci.plugins.workflow.cps.CpsFlowDefinition;
import org.jenkinsci.plugins.workflow.job.WorkflowJob;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

@WithJenkins
class JobCollectorTriggerTest {

    private JenkinsRule jenkins;

    @BeforeEach
    void setUp(JenkinsRule jenkins) {
        this.jenkins = jenkins;
    }

    @Test
    void exportsTriggerOnlyOnPerBuildMetricsWhenEnabled() throws Exception {
        WorkflowJob job = jenkins.createProject(WorkflowJob.class);
        job.setDefinition(new CpsFlowDefinition("echo 'test build'", true));
        jenkins.assertBuildStatus(Result.SUCCESS,
                job.scheduleBuild2(0, new CauseAction(new TimerTrigger.TimerTriggerCause())));

        PrometheusConfiguration config = PrometheusConfiguration.get();
        config.setPerBuildMetrics(true);

        JobCollector collector = new JobCollector();
        assertFalse(findBuildDuration(collector).labelNames.contains("trigger"));

        config.setAppendTriggerLabel(true);
        Sample sample = findBuildDuration(collector);
        assertEquals("timer", sample.labelValues.get(sample.labelNames.indexOf("trigger")));
        assertFalse(collector.collect().stream()
                .flatMap(family -> family.samples.stream())
                .anyMatch(metric -> metric.labelNames.contains("trigger") && !metric.labelNames.contains("number")));
    }

    private static Sample findBuildDuration(JobCollector collector) {
        return collector.collect().stream()
                .flatMap(family -> family.samples.stream())
                .filter(sample -> sample.name.endsWith("_build_duration_milliseconds")
                        && sample.labelNames.contains("number"))
                .findFirst()
                .orElseThrow();
    }
}
