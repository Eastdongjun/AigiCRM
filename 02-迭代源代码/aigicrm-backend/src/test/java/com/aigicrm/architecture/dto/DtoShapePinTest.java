package com.aigicrm.architecture.dto;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 四枚钉（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）：登记簿里每一对「实体 ↔ Request / Response」都要过
 * 出参形状、入参绑定、字段对账、字段过滤那一路。判定写在 {@link DtoShapeChecks} 一处；这里逐对调用，
 * 并且每次都先拿 {@link ShapeSamples} 里那些「错的」证明钉会红。
 */
class DtoShapePinTest {

    static Stream<DtoPair> registered() {
        return DtoPairs.all().stream();
    }

    /** 入参绑定钉只跑有请求体的那些登记行（只做出参的实体没有 Request） */
    static Stream<DtoPair> registeredWithRequest() {
        return DtoPairs.all().stream().filter(pair -> pair.request() != null);
    }

    @ParameterizedTest(name = "出参形状 · {0}")
    @MethodSource("registered")
    void responseJson_matchesTheEntity(DtoPair pair) {
        assertDoesNotThrow(() -> DtoShapeChecks.responseJsonMatchesEntity(pair));
    }

    @ParameterizedTest(name = "入参绑定 · {0}")
    @MethodSource("registeredWithRequest")
    void requestBinding_matchesTheEntity(DtoPair pair) {
        assertDoesNotThrow(() -> DtoShapeChecks.requestBindingMatchesEntity(pair));
    }

    @ParameterizedTest(name = "字段对账 · {0}")
    @MethodSource("registered")
    void fields_matchOneToOne(DtoPair pair) {
        assertDoesNotThrow(() -> DtoShapeChecks.fieldsMatch(pair));
    }

    @ParameterizedTest(name = "字段过滤 · {0}")
    @MethodSource("registered")
    void fieldFilter_keepsTheSameJson(DtoPair pair) {
        assertDoesNotThrow(() -> DtoShapeChecks.fieldFilterKeepsTheSameJson(pair));
    }

    @Test
    void theSampleThatIsWrittenCorrectly_passesAllFour() {
        assertDoesNotThrow(() -> DtoShapeChecks.responseJsonMatchesEntity(ShapeSamples.correct()));
        assertDoesNotThrow(() -> DtoShapeChecks.requestBindingMatchesEntity(ShapeSamples.correct()));
        assertDoesNotThrow(() -> DtoShapeChecks.fieldsMatch(ShapeSamples.correct()));
        assertDoesNotThrow(() -> DtoShapeChecks.fieldFilterKeepsTheSameJson(ShapeSamples.correct()));
    }

    @Test
    void responsePin_goesRedWhenTheConversionIsWrong() {
        assertGoesRed(ShapeSamples.responseMissingField(), DtoShapeChecks::responseJsonMatchesEntity);
        assertGoesRed(ShapeSamples.responseWithExtraField(), DtoShapeChecks::responseJsonMatchesEntity);
        assertGoesRed(ShapeSamples.responseCopiedFromWrongField(), DtoShapeChecks::responseJsonMatchesEntity);
        assertGoesRed(ShapeSamples.childrenNotConverted(), DtoShapeChecks::responseJsonMatchesEntity);
        assertGoesRed(ShapeSamples.childrenDropped(), DtoShapeChecks::responseJsonMatchesEntity);
        assertGoesRed(ShapeSamples.responseExposesIgnoredField(), DtoShapeChecks::responseJsonMatchesEntity);
    }

    @Test
    void requestPin_goesRedWhenTheBindingIsWrong() {
        assertGoesRed(ShapeSamples.requestMissingField(), DtoShapeChecks::requestBindingMatchesEntity);
        assertGoesRed(ShapeSamples.requestCopiedFromWrongField(), DtoShapeChecks::requestBindingMatchesEntity);
    }

    @Test
    void fieldPin_goesRedWhenAnyFieldDiffers_evenIfTheJsonLooksTheSame() {
        assertGoesRed(ShapeSamples.responseMissingField(), DtoShapeChecks::fieldsMatch);
        assertGoesRed(ShapeSamples.responseWithExtraField(), DtoShapeChecks::fieldsMatch);
        // 字段类型变了、JSON 里的数字却长得一样：只有字段对账看得出来
        assertGoesRed(ShapeSamples.responseFieldTypeChanged(), DtoShapeChecks::fieldsMatch);
        assertGoesRed(ShapeSamples.responseExposesIgnoredField(), DtoShapeChecks::fieldsMatch);
        assertGoesRed(ShapeSamples.requestMissingField(), DtoShapeChecks::fieldsMatch);
    }

    @Test
    void nullMustStayNull_aConverterThatBlowsUpOnNullIsCaught() {
        DtoPair pair = ShapeSamples.nullNotSafe();
        assertThrows(NullPointerException.class, () -> DtoShapeChecks.responseJsonMatchesEntity(pair));
    }

    @Test
    void fieldFilterPin_goesRedWhenTheConversionIsWrong() {
        assertGoesRed(ShapeSamples.responseMissingField(), DtoShapeChecks::fieldFilterKeepsTheSameJson);
        assertGoesRed(ShapeSamples.responseWithExtraField(), DtoShapeChecks::fieldFilterKeepsTheSameJson);
        assertGoesRed(ShapeSamples.responseCopiedFromWrongField(), DtoShapeChecks::fieldFilterKeepsTheSameJson);
        assertGoesRed(ShapeSamples.responseExposesIgnoredField(), DtoShapeChecks::fieldFilterKeepsTheSameJson);
        assertGoesRed(ShapeSamples.childrenDropped(), DtoShapeChecks::fieldFilterKeepsTheSameJson);
    }

    @Test
    void fieldFilterPin_goesRedWhenTheRuleIsNotApplied() {
        assertGoesRed(ShapeSamples.correct(), DtoShapeChecks::fieldFilterPin_goesRedWhenTheRuleIsNotApplied);
    }

    @Test
    void registry_neverShrinks() {
        List<DtoPair> all = DtoPairs.all();
        assertTrue(all.size() >= DtoPairs.AT_LEAST,
                "登记簿变短了（现在 " + all.size() + " 行，下限 " + DtoPairs.AT_LEAST + "）");
        assertTrue(all.stream().anyMatch(pair -> pair.request() != null), "登记簿里一行带请求体的都没有，入参绑定钉就是空跑");
    }

    @Test
    void jsonDiff_namesTheExactFieldThatDiffers() {
        JsonNode left = AppJson.mapper().readValue("{\"a\":1,\"list\":[{\"b\":2},{\"b\":3}]}", JsonNode.class);
        JsonNode right = AppJson.mapper().readValue("{\"a\":1,\"list\":[{\"b\":2},{\"b\":4}],\"extra\":true}", JsonNode.class);
        List<String> differences = JsonDiff.between(left, right);
        assertEquals(List.of("$.list[1].b（左边 3，右边 4）", "$.extra（只在右边有: true）"), differences);
        assertTrue(JsonDiff.between(left, left).isEmpty());
    }

    private static void assertGoesRed(DtoPair broken, Consumer<DtoPair> pin) {
        AssertionError failure = assertThrows(AssertionError.class, () -> pin.accept(broken),
                broken + " 应该被钉住，却没有");
        assertFalse(failure.getMessage() == null || failure.getMessage().isBlank(), broken + " 报错没说是哪里不对");
    }
}
