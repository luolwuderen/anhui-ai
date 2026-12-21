package cn.com.css.biz.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TaskRunWorkerTest {

    @Test
    @DisplayName("资料完整度 80% 及以上建议通过")
    void shouldPassWhenMaturityHigh() {
        assertThat(TaskRunWorker.decide(100)).isEqualTo("PASS");
        assertThat(TaskRunWorker.decide(80)).isEqualTo("PASS");
    }

    @Test
    @DisplayName("资料完整度 50%~79% 判为依据不足")
    void shouldBeInsufficientWhenMaturityMiddle() {
        assertThat(TaskRunWorker.decide(79)).isEqualTo("INSUFFICIENT");
        assertThat(TaskRunWorker.decide(50)).isEqualTo("INSUFFICIENT");
    }

    @Test
    @DisplayName("资料完整度低于 50% 或缺省时建议不通过")
    void shouldFailWhenMaturityLow() {
        assertThat(TaskRunWorker.decide(49)).isEqualTo("FAIL");
        assertThat(TaskRunWorker.decide(null)).isEqualTo("FAIL");
    }
}
