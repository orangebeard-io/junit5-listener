package io.orangebeard.selfreport;

import io.orangebeard.client.OrangebeardProperties;
import io.orangebeard.client.OrangebeardV3Client;
import io.orangebeard.client.entity.Attribute;
import io.orangebeard.client.entity.FinishV3TestRun;
import io.orangebeard.client.entity.LogFormat;
import io.orangebeard.client.entity.StartV3TestRun;
import io.orangebeard.client.entity.log.Log;
import io.orangebeard.client.entity.log.LogLevel;
import io.orangebeard.client.entity.suite.StartSuite;
import io.orangebeard.client.entity.suite.Suite;
import io.orangebeard.client.entity.test.FinishTest;
import io.orangebeard.client.entity.test.StartTest;
import io.orangebeard.client.entity.test.TestStatus;
import io.orangebeard.client.entity.test.TestType;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Reports the tests of this project to Orangebeard in the pipelines. The listener of this project cannot do that: its
 * own tests reset the state that it keeps. The settings have names of their own (self_report_...), because the tests
 * must not see orangebeard_... variables. Does nothing without self_report_token.
 */
public class PipelineReporter implements TestExecutionListener {
    /** Tests start launchers too, and those get a reporter as well. Only the first test plan is the real one. */
    private static final AtomicBoolean STARTED = new AtomicBoolean();

    private final Map<String, UUID> suites = new HashMap<>();
    private final Map<String, UUID> tests = new HashMap<>();
    private OrangebeardV3Client client;
    private UUID run;

    private static String setting(String name) {
        return System.getenv().getOrDefault("self_report_" + name, "");
    }

    @Override
    public void testPlanExecutionStarted(TestPlan testPlan) {
        if (!STARTED.compareAndSet(false, true) || setting("token").isEmpty()) {
            return;
        }
        client = new OrangebeardV3Client(setting("endpoint"), setting("token"), setting("project"), true)
                .withRunInfoFile(Path.of(setting("run_info_file")));
        Set<Attribute> attributes = OrangebeardProperties.extractAttributes(setting("attributes"));
        attributes.add(new Attribute("reference_url", setting("referenceUrl")));
        run = client.startTestRun(new StartV3TestRun(setting("testset"), setting("description"), attributes));
    }

    @Override
    public void executionStarted(TestIdentifier test) {
        if (run != null && test.isTest()) {
            quietly(() -> tests.put(test.getUniqueId(), start(test)));
        }
    }

    @Override
    public void executionFinished(TestIdentifier test, TestExecutionResult result) {
        boolean failed = result.getStatus() != TestExecutionResult.Status.SUCCESSFUL;
        if (run == null || !(test.isTest() || failed)) {
            return;
        }
        quietly(() -> {
            // a container only fails when its setup or teardown does: that is reported as a test
            UUID id = test.isTest() ? tests.remove(test.getUniqueId()) : start(test);
            result.getThrowable().ifPresent(cause -> client.log(new Log(run, id, null, stackTrace(cause), LogLevel.ERROR,
                    ZonedDateTime.now(), LogFormat.PLAIN_TEXT)));
            finish(id, failed ? TestStatus.FAILED : TestStatus.PASSED);
        });
    }

    @Override
    public void executionSkipped(TestIdentifier test, String reason) {
        if (run != null) {
            quietly(() -> finish(start(test), TestStatus.SKIPPED));
        }
    }

    @Override
    public void testPlanExecutionFinished(TestPlan testPlan) {
        if (client != null) {
            if (run == null) {
                client.recordRunNotStarted();
            } else {
                quietly(() -> client.finishTestRun(run, new FinishV3TestRun()));
            }
        }
    }

    private UUID start(TestIdentifier test) {
        // [engine:junit-jupiter]/[class:io.orangebeard.listener.SomeTest]/[method:some_test()]
        String className = test.getUniqueIdObject().getSegments().stream().filter(s -> s.getType().equals("class"))
                .map(s -> s.getValue().substring(s.getValue().lastIndexOf('.') + 1)).findFirst().orElse("Other");
        UUID suite = suites.computeIfAbsent(className, name -> {
            List<Suite> started = client.startSuite(new StartSuite(run, null, null, Set.of(), List.of(name)));
            return started.get(started.size() - 1).getSuiteUUID();
        });
        return client.startTest(new StartTest(run, suite, test.getLegacyReportingName(), TestType.TEST, null, Set.of(), ZonedDateTime.now()));
    }

    private void finish(UUID test, TestStatus status) {
        client.finishTest(test, new FinishTest(run, status, ZonedDateTime.now()));
    }

    private static String stackTrace(Throwable cause) {
        StringWriter text = new StringWriter();
        cause.printStackTrace(new PrintWriter(text, true));
        return text.toString();
    }

    /** Reporting must not influence the tests. */
    private static void quietly(Runnable report) {
        try {
            report.run();
        } catch (RuntimeException e) {
            System.err.println("Could not report to Orangebeard: " + e);
        }
    }
}
