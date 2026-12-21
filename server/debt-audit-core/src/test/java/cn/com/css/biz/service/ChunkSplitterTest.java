package cn.com.css.biz.service;

import cn.com.css.biz.dto.SliceStrategy;
import cn.com.css.biz.service.ChunkSplitter.ChunkSlice;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ChunkSplitterTest {

    private final ChunkSplitter splitter = new ChunkSplitter();

    private SliceStrategy strategy(int chunkSize, int overlap, int tableMax, boolean headingDetect) {
        return new SliceStrategy(chunkSize, overlap, 40, tableMax, headingDetect);
    }

    @Test
    @DisplayName("按标题切分章节，标题行并入正文并作为章节标注")
    void shouldSplitByHeading() {
        String text = "第一章 总则\n加强资金使用管理。\n第二章 偿还\n落实偿债资金来源。";

        List<ChunkSlice> slices = splitter.split(text, strategy(500, 80, 1200, true));

        assertThat(slices).hasSize(2);
        assertThat(slices.get(0).section()).isEqualTo("第一章 总则");
        assertThat(slices.get(0).content()).contains("第一章 总则").contains("加强资金使用管理");
        assertThat(slices.get(1).section()).isEqualTo("第二章 偿还");
        assertThat(slices.get(1).content()).contains("落实偿债资金来源");
        assertThat(slices).allSatisfy(slice -> assertThat(slice.type()).isEqualTo(ChunkSplitter.TYPE_TEXT));
    }

    @Test
    @DisplayName("关闭标题识别后整段按长度切分，章节取首行")
    void shouldIgnoreHeadingWhenDisabled() {
        String text = "第一章 总则\n加强资金使用管理。\n第二章 偿还\n落实偿债资金来源。";

        List<ChunkSlice> slices = splitter.split(text, strategy(500, 80, 1200, false));

        assertThat(slices).hasSize(1);
        assertThat(slices.get(0).section()).isEqualTo("第一章 总则");
        assertThat(slices.get(0).content()).contains("第二章 偿还");
    }

    @Test
    @DisplayName("超过目标长度时切分，新片段前置上一片段尾部重叠字符")
    void shouldApplyOverlap() {
        String text = "A".repeat(100) + "B".repeat(100) + "C".repeat(50);

        List<ChunkSlice> slices = splitter.split(text, strategy(100, 20, 1200, true));

        assertThat(slices).hasSize(3);
        assertThat(slices.get(0).content()).isEqualTo("A".repeat(100));
        assertThat(slices.get(1).content()).startsWith("A".repeat(20)).contains("B".repeat(50));
        assertThat(slices.get(2).content()).startsWith(slices.get(1).content().substring(80));
        assertThat(slices).allSatisfy(slice -> assertThat(slice.content().length()).isLessThanOrEqualTo(100));
    }

    @Test
    @DisplayName("重叠为 0 时不前置上一片段内容")
    void shouldNotOverlapWhenDisabled() {
        String text = "A".repeat(100) + "B".repeat(100) + "C".repeat(50);

        List<ChunkSlice> slices = splitter.split(text, strategy(100, 0, 1200, true));

        assertThat(slices).hasSize(3);
        assertThat(slices.get(1).content()).isEqualTo("B".repeat(100));
        assertThat(slices.get(2).content()).isEqualTo("C".repeat(50));
    }

    @Test
    @DisplayName("表格块整块作为 TABLE 片段，不与正文混切")
    void shouldKeepTableAsChunk() {
        String text = "一、测算范围\n项目收益应当覆盖债券本息。\n| 项目 | 金额 |\n| 租金 | 3120 |\n| 服务费 | 480 |\n测算期与债券期限匹配。";

        List<ChunkSlice> slices = splitter.split(text, strategy(500, 80, 1200, true));

        assertThat(slices).hasSize(3);
        assertThat(slices.get(0).type()).isEqualTo(ChunkSplitter.TYPE_TEXT);
        assertThat(slices.get(1).type()).isEqualTo(ChunkSplitter.TYPE_TABLE);
        assertThat(slices.get(1).content()).contains("| 项目 | 金额 |").contains("服务费");
        assertThat(slices.get(1).section()).isEqualTo("一、测算范围");
        assertThat(slices.get(2).type()).isEqualTo(ChunkSplitter.TYPE_TEXT);
        assertThat(slices.get(2).content()).contains("测算期与债券期限匹配");
    }

    @Test
    @DisplayName("表格超过上限时按行拆分，拆出片段重复首行表头")
    void shouldSplitOversizedTableWithHeader() {
        StringBuilder text = new StringBuilder("| 项目 | 金额 | 说明 |\n");
        for (int i = 0; i < 12; i++) {
            text.append("| 收入项").append(i).append(" | ").append(10000 + i)
                    .append(" | 区域同类项目均价参考 |\n");
        }

        List<ChunkSlice> slices = splitter.split(text.toString(), strategy(500, 80, 120, true));

        assertThat(slices.size()).isGreaterThan(1);
        assertThat(slices).allSatisfy(slice -> {
            assertThat(slice.type()).isEqualTo(ChunkSplitter.TYPE_TABLE);
            assertThat(slice.content()).startsWith("| 项目 | 金额 | 说明 |");
        });
    }

    @Test
    @DisplayName("正文为空白时返回空列表，超长标题不当标题")
    void shouldIgnoreBlankAndLongHeading() {
        assertThat(splitter.split("  \n\n ", strategy(500, 80, 1200, true))).isEmpty();

        String longHeading = "第一章 总则" + "关于专项债券资金使用管理若干具体问题的补充说明与执行口径".repeat(3);
        List<ChunkSlice> slices = splitter.split(longHeading + "\n正文内容。", strategy(500, 80, 1200, true));
        assertThat(slices).hasSize(1);
        assertThat(slices.get(0).section()).isEqualTo(longHeading.substring(0, 40));
    }
}
