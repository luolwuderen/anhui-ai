package cn.com.css.biz.service;

import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.QualitySampleStatsVO;
import cn.com.css.biz.dto.SaveQualitySampleRequest;
import cn.com.css.biz.entity.BizPilotBatch;
import cn.com.css.biz.entity.BizPilotProject;
import cn.com.css.biz.entity.BizQualitySample;
import cn.com.css.biz.entity.BizTaskRunProjectItem;
import cn.com.css.biz.mapper.BizPilotBatchMapper;
import cn.com.css.biz.mapper.BizPilotProjectMapper;
import cn.com.css.biz.mapper.BizQualitySampleMapper;
import cn.com.css.biz.mapper.BizTaskRunProjectItemMapper;
import cn.com.css.biz.service.impl.QualitySampleServiceImpl;
import cn.com.css.common.exception.BizException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class QualitySampleServiceTest {

    @Mock
    private BizQualitySampleMapper sampleMapper;
    @Mock
    private BizPilotBatchMapper batchMapper;
    @Mock
    private BizPilotProjectMapper pilotProjectMapper;
    @Mock
    private BizTaskRunProjectItemMapper runItemMapper;
    @Mock
    private PilotService pilotService;

    private QualitySampleService service;

    @BeforeEach
    void setUp() {
        service = new QualitySampleServiceImpl(sampleMapper, batchMapper, pilotProjectMapper,
                runItemMapper, pilotService);
        LoginUser user = new LoginUser(1L, "admin", "张伟", 3L,
                new ArrayList<>(List.of("SYS_ADMIN")), new ArrayList<>());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("抽检项目不属于该批次时拒绝保存")
    void createRejectsForeignProject() {
        when(pilotService.require(1L)).thenReturn(batch());
        BizPilotProject project = project(2L);
        when(pilotProjectMapper.selectById(2L)).thenReturn(project);

        assertThatThrownBy(() -> service.create(request("PASS", "PASS")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("抽检项目不属于该试点批次");
    }

    @Test
    @DisplayName("人工结论与 AI 一致时自动判定为一致并回填批次一致率")
    void createMarksConsistent() {
        when(pilotService.require(1L)).thenReturn(batch());
        when(pilotProjectMapper.selectById(2L)).thenReturn(project(1L));
        when(sampleMapper.countByNoPrefix(any())).thenReturn(0);
        when(sampleMapper.selectSampleStats(1L)).thenReturn(stats(11, 10, "90.91"));
        when(batchMapper.updateById(any(BizPilotBatch.class))).thenReturn(1);
        org.mockito.Mockito.doAnswer(invocation -> {
            ((BizQualitySample) invocation.getArgument(0)).setId(55L);
            return 1;
        }).when(sampleMapper).insert(any(BizQualitySample.class));

        Long id = service.create(request("PASS", "PASS"));

        assertThat(id).isEqualTo(55L);
        ArgumentCaptor<BizQualitySample> captor = ArgumentCaptor.forClass(BizQualitySample.class);
        verify(sampleMapper).insert(captor.capture());
        BizQualitySample saved = captor.getValue();
        assertThat(saved.getSampleNo()).startsWith("QC-");
        assertThat(saved.getConsistent()).isEqualTo(1);
        assertThat(saved.getStatus()).isEqualTo("DONE");
        assertThat(saved.getProjectId()).isEqualTo(1001L);
        ArgumentCaptor<BizPilotBatch> batchCaptor = ArgumentCaptor.forClass(BizPilotBatch.class);
        verify(batchMapper).updateById(batchCaptor.capture());
        assertThat(batchCaptor.getValue().getConsistencyRate()).isEqualByComparingTo("90.91");
    }

    @Test
    @DisplayName("AI 与人工结论不一致时记录差异并判定为不一致")
    void createMarksInconsistent() {
        when(pilotService.require(1L)).thenReturn(batch());
        when(pilotProjectMapper.selectById(2L)).thenReturn(project(1L));
        when(sampleMapper.countByNoPrefix(any())).thenReturn(3);
        when(sampleMapper.selectSampleStats(1L)).thenReturn(stats(4, 3, "75.00"));
        when(batchMapper.updateById(any(BizPilotBatch.class))).thenReturn(1);

        SaveQualitySampleRequest request = request("PASS", "FAIL");
        request.setDiffReason("人工复核补充材料后改判");
        service.create(request);

        ArgumentCaptor<BizQualitySample> captor = ArgumentCaptor.forClass(BizQualitySample.class);
        verify(sampleMapper).insert(captor.capture());
        assertThat(captor.getValue().getConsistent()).isZero();
        assertThat(captor.getValue().getDiffReason()).contains("改判");
        assertThat(captor.getValue().getSampleNo()).isEqualTo("QC-" + ym() + "-004");
    }

    @Test
    @DisplayName("未传 AI 结论时回填该审核项的 AI 结论")
    void createFillsAiConclusionFromRunItem() {
        BizPilotBatch batch = batch();
        when(pilotService.require(1L)).thenReturn(batch);
        when(pilotProjectMapper.selectById(2L)).thenReturn(project(1L));
        BizTaskRunProjectItem item = new BizTaskRunProjectItem();
        item.setProjectId(1001L);
        item.setDim("材料合规性：实施方案盖章规范性核验");
        item.setConclusion("INSUFFICIENT");
        when(runItemMapper.selectByRunId(21L)).thenReturn(List.of(item));
        when(sampleMapper.countByNoPrefix(any())).thenReturn(0);
        when(sampleMapper.selectSampleStats(1L)).thenReturn(stats(1, 1, "100.00"));

        service.create(request(null, "INSUFFICIENT"));

        ArgumentCaptor<BizQualitySample> captor = ArgumentCaptor.forClass(BizQualitySample.class);
        verify(sampleMapper).insert(captor.capture());
        assertThat(captor.getValue().getAiConclusion()).isEqualTo("INSUFFICIENT");
        assertThat(captor.getValue().getConsistent()).isEqualTo(1);
    }

    private String ym() {
        return java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMM"));
    }

    private SaveQualitySampleRequest request(String ai, String human) {
        SaveQualitySampleRequest request = new SaveQualitySampleRequest();
        request.setBatchId(1L);
        request.setPilotProjectId(2L);
        request.setDim("材料合规性：实施方案盖章规范性核验");
        request.setAiConclusion(ai);
        request.setHumanConclusion(human);
        return request;
    }

    private BizPilotBatch batch() {
        BizPilotBatch batch = new BizPilotBatch();
        batch.setId(1L);
        batch.setTaskId(9L);
        batch.setRunId(21L);
        batch.setStatus("COMPLETED");
        return batch;
    }

    private BizPilotProject project(Long batchId) {
        BizPilotProject project = new BizPilotProject();
        project.setId(2L);
        project.setBatchId(batchId);
        project.setProjectId(1001L);
        project.setProjectCode("3401002026001");
        project.setProjectName("城东区产业园区基础设施建设项目");
        return project;
    }

    private QualitySampleStatsVO stats(int total, int consistent, String rate) {
        QualitySampleStatsVO stats = new QualitySampleStatsVO();
        stats.setTotal(total);
        stats.setConsistent(consistent);
        stats.setInconsistent(total - consistent);
        stats.setRate(new BigDecimal(rate));
        return stats;
    }
}
