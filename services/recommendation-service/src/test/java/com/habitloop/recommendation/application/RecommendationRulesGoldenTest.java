package com.habitloop.recommendation.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

class RecommendationRulesGoldenTest {

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private final RecommendationRules rules = new RecommendationRules();

    @ParameterizedTest(name = "{0}")
    @MethodSource("goldenFixtures")
    void matchesGoldenRecommendationsAndThresholds(String fixtureName, Resource fixtureResource) throws IOException {
        GoldenFixture fixture;
        try (var input = fixtureResource.getInputStream()) {
            fixture = objectMapper.readValue(input, GoldenFixture.class);
        }
        assertThat(rules.evaluate(fixture.activity(), fixture.summary(), fixture.timing()))
                .as(fixtureName)
                .containsExactlyElementsOf(fixture.expected());
    }

    static Stream<Arguments> goldenFixtures() throws IOException {
        Resource[] fixtures =
                new PathMatchingResourcePatternResolver().getResources("classpath:golden/*.json");
        assertThat(fixtures).isNotEmpty();
        return Arrays.stream(fixtures).map(resource -> Arguments.of(resource.getFilename(), resource));
    }

    private record GoldenFixture(
            ActivityData activity,
            ActivitySummary summary,
            ActivityTiming timing,
            List<RuleRecommendation> expected) {}
}
