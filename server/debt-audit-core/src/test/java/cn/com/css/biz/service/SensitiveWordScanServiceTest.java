package cn.com.css.biz.service;

import cn.com.css.biz.ai.component.SmallModelClient;
import cn.com.css.biz.config.SmallModelProperties;
import cn.com.css.biz.dto.SensitiveScanRequest;
import cn.com.css.biz.dto.SensitiveScanVO;
import cn.com.css.biz.entity.BizSensitiveWord;
import cn.com.css.biz.mapper.BizParseSensitiveHitMapper;
import cn.com.css.biz.mapper.BizSensitiveWordMapper;
import cn.com.css.biz.service.impl.SensitiveWordScanServiceImpl;
import cn.com.css.common.exception.BizException;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class SensitiveWordScanServiceTest {

    @Mock
    private BizSensitiveWordMapper wordMapper;
    @Mock
    private BizParseSensitiveHitMapper hitMapper;

    private SensitiveWordScanService service;

    @BeforeEach
    void setUp() {
        SmallModelProperties properties = new SmallModelProperties();
        SmallModelClient client = new SmallModelClient(properties, new ObjectMapper());
        service = new SensitiveWordScanServiceImpl(wordMapper, hitMapper, client, properties, new ObjectMapper());
    }

    @Test
    @DisplayName("红线词命中即拦截并统计红线/提示数量")
    void blocksOnRedLineWord() {
        when(wordMapper.selectList(any())).thenReturn(List.of(
                word("虚假申报", "RED_LINE", "RED", "BLOCK"),
                word("收益覆盖不足", "RISK", "AMBER", "WARN")));

        SensitiveScanVO result = service.scan(request("经核查存在虚假申报情形，且收益覆盖不足。"));

        assertThat(result.isBlocked()).isTrue();
        assertThat(result.getTotal()).isEqualTo(2);
        assertThat(result.getRedHits()).isEqualTo(1);
        assertThat(result.getAmberHits()).isEqualTo(1);
        assertThat(result.getMethod()).isEqualTo("DICTIONARY");
        assertThat(result.getNotice()).contains("词库");
        assertThat(result.getHits().get(0).getSnippet()).contains("虚假申报");
        verify(hitMapper, never()).insert(any(cn.com.css.biz.entity.BizParseSensitiveHit.class));
    }

    @Test
    @DisplayName("关联解析任务时命中结果落库留痕")
    void persistsHitsWhenTaskProvided() {
        when(wordMapper.selectList(any())).thenReturn(List.of(word("未批先建", "RED_LINE", "RED", "BLOCK")));
        SensitiveScanRequest request = request("项目存在未批先建问题");
        request.setParseTaskId(9L);

        SensitiveScanVO result = service.scan(request);

        assertThat(result.isBlocked()).isTrue();
        verify(hitMapper, times(1)).insert(any(cn.com.css.biz.entity.BizParseSensitiveHit.class));
    }

    @Test
    @DisplayName("仅提示级命中不拦截")
    void doesNotBlockOnWarning() {
        when(wordMapper.selectList(any())).thenReturn(List.of(word("资本金不到位", "RISK", "AMBER", "WARN")));

        SensitiveScanVO result = service.scan(request("资本金不到位，需补充说明"));

        assertThat(result.isBlocked()).isFalse();
        assertThat(result.getAmberHits()).isEqualTo(1);
    }

    @Test
    @DisplayName("空文本拒绝扫描")
    void rejectsBlankText() {
        assertThatThrownBy(() -> service.scan(request(" ")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("待扫描文本");
    }

    private SensitiveScanRequest request(String text) {
        SensitiveScanRequest request = new SensitiveScanRequest();
        request.setText(text);
        return request;
    }

    private BizSensitiveWord word(String text, String category, String level, String action) {
        BizSensitiveWord word = new BizSensitiveWord();
        word.setWord(text);
        word.setCategory(category);
        word.setLevel(level);
        word.setAction(action);
        word.setStatus(1);
        return word;
    }
}
