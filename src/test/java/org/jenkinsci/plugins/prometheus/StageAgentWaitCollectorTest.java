package org.jenkinsci.plugins.prometheus;

import hudson.model.Label;
import hudson.model.Result;
import io.prometheus.client.Collector.MetricFamilySamples.Sample;
import org.jenkinsci.plugins.prometheus.config.PrometheusConfiguration;
import org.jenkinsci.plugins.workflow.cps.CpsFlowDefinition;
import org.jenkinsci.plugins.workflow.job.WorkflowJob;
import org.jenkinsci.plugins.workflow.job.WorkflowRun;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@WithJenkins
class StageAgentWaitCollectorTest {

    private JenkinsRule jenkins;

    @BeforeEach
    void setUp(JenkinsRule jenkins) {
        this.jenkins = jenkins;
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "stage('Deploy') { node('deploy-agent') { } } | Deploy",
            "node('deploy-agent') { } | ''"
    })
    void exportsAnOptInSampleOnlyWhileTheBuildWaitsForAnAgent(String script, String stage) throws Exception {
        WorkflowJob job = jenkins.createProject(WorkflowJob.class, "agent-wait");
        job.setDefinition(new CpsFlowDefinition(script, true));
        WorkflowRun run = job.scheduleBuild2(0).waitForStart();

        StageAgentWaitCollector collector = new StageAgentWaitCollector();
        assertTrue(collector.collect().isEmpty());

        PrometheusConfiguration.get().setCollectStageAgentWait(true);
        Sample waiting = sample(collector, run);
        assertNotNull(waiting);
        assertEquals("default_jenkins_builds_stage_agent_wait_seconds", waiting.name);
        assertEquals(List.of("jenkins_job", "number", "stage"), waiting.labelNames);
        assertEquals(List.of("agent-wait", "1", stage), waiting.labelValues);
        assertTrue(waiting.value > 0);

        PrometheusConfiguration.get().setCollectStageAgentWait(false);
        assertTrue(collector.collect().isEmpty());
        PrometheusConfiguration.get().setCollectStageAgentWait(true);

        jenkins.createOnlineSlave(Label.get("deploy-agent"));
        jenkins.waitForCompletion(run);
        jenkins.assertBuildStatus(Result.SUCCESS, run);
        assertTrue(collector.collect().isEmpty());
    }

    private static Sample sample(StageAgentWaitCollector collector, WorkflowRun run) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        do {
            List<io.prometheus.client.Collector.MetricFamilySamples> families = collector.collect();
            if (!families.isEmpty()) {
                assertEquals(1, families.get(0).samples.size());
                return families.get(0).samples.get(0);
            }
            Thread.sleep(100);
        } while (run.isBuilding() && System.nanoTime() < deadline);
        return null;
    }
}
