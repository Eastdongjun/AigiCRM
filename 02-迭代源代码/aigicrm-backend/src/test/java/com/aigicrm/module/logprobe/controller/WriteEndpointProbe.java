package com.aigicrm.module.logprobe.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.Map;

/**
 * 【TEST-GAP-PC-DEFECTS-DELTA-20261216 · CHK-20261215-04】只给 {@code LogAspectTest} 用的「假写接口」。
 *
 * <p>{@code LogAspect} 的切点按「{@code com.aigicrm.module..controller..} 包里的方法 + 方法上带
 * {@code @PostMapping / @PutMapping / @DeleteMapping}」挑。此前那份测试是直接调切面的通知方法，切点表达式本身从来没被验过——
 * 把切点里的 {@code PutMapping} 那一项去掉，「修改不记操作日志」它照样绿。要验切点，就得有一个真放在那样的包里、
 * 方法上真带着那几个注解的类，再经 AspectJ 的代理去调。</p>
 *
 * <p>它不是控制器：没有 {@code @RestController}、没有 {@code @Component}，只在测试代码里；
 * 接口清单（{@code ControllerEndpoints}）按 {@code @RestController} 挑类，看不到它。</p>
 */
public class WriteEndpointProbe {

    @GetMapping("/probe/{id}")
    public String read(@PathVariable Long id) {
        return "read";
    }

    @PostMapping("/probe")
    public String create(@RequestBody Map<String, Object> body) {
        return "created";
    }

    @PutMapping("/probe/{id}")
    public String update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return "updated";
    }

    @DeleteMapping("/probe/{id}")
    public void remove(@PathVariable Long id) {
    }

    @PutMapping("/probe/{id}/failing")
    public String updateAndFail(@PathVariable Long id) {
        throw new IllegalStateException("改不了");
    }

    @DeleteMapping("/probe/{id}/failing")
    public void removeAndFail(@PathVariable Long id) {
        throw new IllegalStateException("删不了");
    }
}
