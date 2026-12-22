package cn.com.css.biz.service;

import cn.com.css.biz.dto.RegionTreeVO;
import cn.com.css.biz.entity.BizRegion;
import cn.com.css.biz.mapper.BizRegionMapper;
import cn.com.css.biz.service.impl.RegionServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegionServiceTest {

    @Mock
    private BizRegionMapper regionMapper;

    private RegionService regionService;

    private final List<BizRegion> regions = List.of(
            region("340000", "安徽省", "", 1),
            region("340100", "合肥市", "340000", 2),
            region("340102", "瑶海区", "340100", 3),
            region("340103", "庐阳区", "340100", 3),
            region("340400", "淮南市", "340000", 2),
            region("340422", "寿县", "340400", 3)
    );

    @BeforeEach
    void setUp() {
        regionService = new RegionServiceImpl(regionMapper);
        when(regionMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(regions);
    }

    @Test
    @DisplayName("构建省市区划树")
    void shouldBuildTree() {
        List<RegionTreeVO> tree = regionService.tree();

        assertThat(tree).hasSize(1);
        RegionTreeVO province = tree.get(0);
        assertThat(province.getCode()).isEqualTo("340000");
        assertThat(province.getChildren()).hasSize(2);
        RegionTreeVO hefei = province.getChildren().get(0);
        assertThat(hefei.getChildren()).extracting(RegionTreeVO::getCode)
                .containsExactly("340102", "340103");
    }

    @Test
    @DisplayName("选择上级区划时返回全部下级编码与兼容名称")
    void shouldReturnDescendantScope() {
        assertThat(regionService.scopeCodes("340100"))
                .containsExactlyInAnyOrder("340100", "340102", "340103");
        assertThat(regionService.scopeNames("340100"))
                .containsExactlyInAnyOrder("合肥市", "瑶海区", "庐阳区");
        assertThat(regionService.scopeNames("340000"))
                .contains("安徽省", "淮南市", "寿县")
                .doesNotContain("市本级", "省本级");
    }

    @Test
    @DisplayName("解析完整区划串时优先匹配区县，并可由项目编码推断市本级")
    void shouldResolveRegionTextAndProjectCode() {
        assertThat(regionService.resolveCode("淮南市寿县", null)).isEqualTo("340422");
        assertThat(regionService.resolveCode("340102", null)).isEqualTo("340102");
        assertThat(regionService.resolveCode("市本级", "3404222026001")).isEqualTo("340400");
        assertThat(regionService.resolveCode("省本级", null)).isEqualTo("340000");
        assertThat(regionService.resolveCode("未知区划", "3401022026001")).isEqualTo("340102");
        assertThat(regionService.resolveCode("未知区划", "X-001")).isNull();
    }

    private BizRegion region(String code, String name, String parentCode, int level) {
        BizRegion region = new BizRegion();
        region.setCode(code);
        region.setName(name);
        region.setParentCode(parentCode);
        region.setLevel(level);
        region.setStatus(1);
        region.setSortNo(Integer.valueOf(code));
        return region;
    }
}
