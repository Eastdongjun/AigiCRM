package com.aigicrm.architecture.dto;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.Result;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** {@link ControllerHttpSupport} 自己灵不灵：门面能不能自动组装、业务异常是不是按应用自己的规矩变成响应 */
class ControllerHttpSupportTest {

    @Test
    void aControllerBehindAFacade_isAssembledWithTheDoubleGivenForTheService() {
        OrderService service = mock(OrderService.class);
        when(service.name()).thenReturn("替身给的");
        MockMvc mvc = ControllerHttpSupport.mockMvc(OrderController.class, Map.of(OrderService.class, service));

        JsonNode data = ControllerHttpSupport.data(mvc, get("/api/sample/name"));

        assertEquals("替身给的", data.asString(), "控制器 → 门面 → 服务这条线应该接通，并且用的是给的那个替身");
        verify(service).name();
    }

    @Test
    void aBusinessException_becomesTheSameResponseAsInProduction() {
        MockMvc mvc = ControllerHttpSupport.mockMvc(OrderController.class, Map.of());

        MvcResult result = ControllerHttpSupport.perform(mvc, get("/api/sample/boom"));
        JsonNode body = ControllerHttpSupport.body(mvc, get("/api/sample/boom"));

        assertEquals(400, result.getResponse().getStatus());
        assertEquals(400, body.get("code").asInt());
        assertEquals("不行", body.get("message").asString());
    }

    static class OrderService {
        String name() {
            return "真的服务";
        }
    }

    static class OrderFacade {
        private final OrderService service;

        OrderFacade(OrderService service) {
            this.service = service;
        }

        String name() {
            return service.name();
        }
    }

    @RestController
    @RequestMapping("/api/sample")
    static class OrderController {
        private final OrderFacade facade;

        OrderController(OrderFacade facade) {
            this.facade = facade;
        }

        @GetMapping("/name")
        Result<String> name() {
            return Result.ok(facade.name());
        }

        @GetMapping("/boom")
        Result<Void> boom() {
            throw new BusinessException(400, "不行");
        }
    }
}
