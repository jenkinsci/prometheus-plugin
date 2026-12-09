package org.jenkinsci.plugins.prometheus.collectors.builds;

import hudson.model.Cause;
import hudson.model.Run;
import hudson.triggers.SCMTrigger;
import hudson.triggers.TimerTrigger;
import org.jenkinsci.plugins.prometheus.config.PrometheusConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JobLabelTest {

    @Test
    void keepsExistingLabelsByDefault() {
        PrometheusConfiguration config = mock(PrometheusConfiguration.class);
        Run<?, ?> run = mock(Run.class);
        when(run.getNumber()).thenReturn(7);

        try (MockedStatic<PrometheusConfiguration> configuration = mockStatic(PrometheusConfiguration.class)) {
            configuration.when(PrometheusConfiguration::get).thenReturn(config);

            assertArrayEquals(new String[]{"jenkins_job", "number"},
                    JobLabel.getPerBuildLabelNames(new String[]{"jenkins_job"}));
            assertArrayEquals(new String[]{"example", "7"},
                    JobLabel.getPerBuildLabelValues(new String[]{"example"}, run));
            verify(run, never()).getCauses();
        }
    }

    @ParameterizedTest
    @MethodSource("triggerCauses")
    void appendsTriggerCategory(List<Cause> causes, String expected) {
        PrometheusConfiguration config = mock(PrometheusConfiguration.class);
        when(config.isAppendTriggerLabel()).thenReturn(true);
        when(config.getLabeledBuildParameterNamesAsArray()).thenReturn(new String[0]);
        Run<?, ?> run = mock(Run.class);
        when(run.getNumber()).thenReturn(7);
        when(run.getCauses()).thenReturn(causes);

        try (MockedStatic<PrometheusConfiguration> configuration = mockStatic(PrometheusConfiguration.class)) {
            configuration.when(PrometheusConfiguration::get).thenReturn(config);

            assertArrayEquals(new String[]{"jenkins_job", "number", "trigger"},
                    JobLabel.getPerBuildLabelNames(new String[]{"jenkins_job"}));
            assertArrayEquals(new String[]{"example", "7", expected},
                    JobLabel.getPerBuildLabelValues(new String[]{"example"}, run));
        }
    }

    static Stream<Arguments> triggerCauses() {
        return Stream.of(
                Arguments.of(List.of(new Cause.UserIdCause("example-user")), "user"),
                Arguments.of(List.of(new TimerTrigger.TimerTriggerCause()), "timer"),
                Arguments.of(List.of(new SCMTrigger.SCMTriggerCause("")), "scm"),
                Arguments.of(List.of(mock(Cause.UpstreamCause.class)), "upstream"),
                Arguments.of(List.of(mock(Cause.class)), "other"),
                Arguments.of(List.of(), "other"),
                Arguments.of(List.of(new TimerTrigger.TimerTriggerCause(), new Cause.UserIdCause("example-user")), "timer"));
    }

    @Test
    void retainsConfiguredParameterWhenTriggerLabelAlreadyExists() {
        PrometheusConfiguration config = mock(PrometheusConfiguration.class);
        when(config.isAppendTriggerLabel()).thenReturn(true);
        when(config.getLabeledBuildParameterNamesAsArray()).thenReturn(new String[]{"trigger"});
        Run<?, ?> run = mock(Run.class);
        when(run.getNumber()).thenReturn(7);

        try (MockedStatic<PrometheusConfiguration> configuration = mockStatic(PrometheusConfiguration.class)) {
            configuration.when(PrometheusConfiguration::get).thenReturn(config);

            assertArrayEquals(new String[]{"jenkins_job", "trigger", "number"},
                    JobLabel.getPerBuildLabelNames(new String[]{"jenkins_job", "trigger"}));
            assertArrayEquals(new String[]{"example", "parameter-value", "7"},
                    JobLabel.getPerBuildLabelValues(new String[]{"example", "parameter-value"}, run));
            verify(run, never()).getCauses();
        }
    }
}
