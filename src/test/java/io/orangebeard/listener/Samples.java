package io.orangebeard.listener;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Test classes that are run by {@link OrangebeardExtensionIntegrationTest} through the JUnit launcher, with
 * the extension, to see what is reported. They are not run by Maven: this class is not a test class itself, and
 * nested classes are not picked up on their own.
 */
class Samples {

    @ExtendWith(OrangebeardExtension.class)
    static class Mixed {
        @Test
        void passes() {
        }

        @Test
        void fails() {
            fail("boom");
        }

        @Test
        void aborts() {
            assumeTrue(false, "not applicable");
        }

        @Test
        @Disabled("not today")
        void disabled() {
        }

        @Nested
        class Inner {
            @Test
            void passesToo() {
            }
        }
    }

    /**
     * Two parameterized tests whose cases get the same names ("[1] true", "[2] false"), a repeated test and a
     * parameterized test with a display name.
     */
    @ExtendWith(OrangebeardExtension.class)
    static class Parameterized {
        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        void reviewed(boolean value) {
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        void filtered(boolean value) {
        }

        @RepeatedTest(2)
        void repeated() {
        }

        @ParameterizedTest
        @ValueSource(ints = 1)
        @DisplayName("Named test")
        void named(int value) {
        }
    }

    @ExtendWith(OrangebeardExtension.class)
    static class BrokenSetup {
        @BeforeAll
        static void setUp() {
            throw new IllegalStateException("setup failed");
        }

        @Test
        void neverRuns() {
        }
    }

    @ExtendWith(OrangebeardExtension.class)
    static class ParallelA {
        @Test
        void one() {
        }

        @Test
        void two() {
        }
    }

    @ExtendWith(OrangebeardExtension.class)
    static class ParallelB {
        @Test
        void one() {
        }

        @Test
        void two() {
        }
    }

    @ExtendWith(OrangebeardExtension.class)
    static class ParallelC {
        @Test
        void one() {
        }

        @Test
        void two() {
        }
    }
}
