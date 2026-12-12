package org.jenkinsci.plugins.prometheus;

import hudson.model.Queue;
import hudson.model.Run;
import io.prometheus.client.Collector;
import io.prometheus.client.Gauge;
import jenkins.model.Jenkins;
import org.jenkinsci.plugins.prometheus.config.PrometheusConfiguration;
import org.jenkinsci.plugins.prometheus.config.disabledmetrics.MetricStatusChecker;
import org.jenkinsci.plugins.workflow.actions.LabelAction;
import org.jenkinsci.plugins.workflow.actions.ThreadNameAction;
import org.jenkinsci.plugins.workflow.graph.FlowNode;
import org.jenkinsci.plugins.workflow.support.steps.ExecutorStepExecution.PlaceholderTask;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class StageAgentWaitCollector extends Collector {

    private static final Logger LOGGER = LoggerFactory.getLogger(StageAgentWaitCollector.class);

    @Override
    public List<MetricFamilySamples> collect() {
        PrometheusConfiguration config = PrometheusConfiguration.get();
        if (!config.isCollectStageAgentWait()) {
            return List.of();
        }

        Map<List<String>, Long> waits = new HashMap<>();
        long now = System.currentTimeMillis();
        for (Queue.BuildableItem item : Jenkins.get().getQueue().getBuildableItems()) {
            if (item.isPending() || !(item.task instanceof PlaceholderTask)) {
                continue;
            }
            PlaceholderTask task = (PlaceholderTask) item.task;
            Run<?, ?> run = task.run();
            if (run == null || !run.isBuilding() || !MetricStatusChecker.isJobEnabled(run.getParent().getFullName())) {
                continue;
            }
            try {
                String stage = findStage(task.getNode());
                if (stage != null) {
                    List<String> labels = List.of(run.getParent().getFullName(), Integer.toString(run.getNumber()), stage);
                    waits.merge(labels, Math.max(0L, now - item.getInQueueSince()), Math::max);
                }
            } catch (IOException e) {
                LOGGER.debug("Could not resolve the stage for queue item {}", item.getId(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return List.of();
            }
        }

        if (waits.isEmpty()) {
            return List.of();
        }
        Gauge gauge = Gauge.build()
                .namespace(config.getDefaultNamespace())
                .subsystem("jenkins_builds")
                .name("stage_agent_wait_seconds")
                .help("Time a Pipeline build stage has been queued for an agent or executor in seconds.")
                .labelNames("jenkins_job", "number", "stage")
                .create();
        waits.forEach((labels, millis) -> gauge.labels(labels.toArray(new String[0])).set(millis / 1000.0));
        return gauge.collect();
    }

    private static String findStage(FlowNode node) {
        if (node == null) {
            return null;
        }
        for (FlowNode block : node.getEnclosingBlocks()) {
            LabelAction label = block.getPersistentAction(LabelAction.class);
            if (label != null && !(label instanceof ThreadNameAction)) {
                return label.getDisplayName();
            }
        }
        return null;
    }
}
