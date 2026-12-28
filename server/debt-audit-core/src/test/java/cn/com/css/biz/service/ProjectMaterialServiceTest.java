package cn.com.css.biz.service;

import cn.com.css.biz.dto.ProjectMaterialVO;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizProjectFile;
import cn.com.css.biz.event.ProjectDataReadyEvent;
import cn.com.css.biz.mapper.BizProjectFileMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.service.impl.ProjectMaterialServiceImpl;
import cn.com.css.common.exception.BizException;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectMaterialServiceTest {

    @Mock
    private BizProjectMapper projectMapper;
    @Mock
    private BizProjectFileMapper fileMapper;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private ProjectMaterialService service;
    private BizProject project;

    @BeforeEach
    void setUp() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, BizProjectFile.class);
        TableInfoHelper.initTableInfo(assistant, BizProject.class);
        project = project();
        service = new ProjectMaterialServiceImpl(projectMapper, fileMapper, eventPublisher);
        lenient().when(projectMapper.selectById(1L)).thenReturn(project);
        lenient().when(fileMapper.selectById(11L)).thenReturn(file(11L, 1, 0));
    }

    @Test
    @DisplayName("必传材料全部上传时发布材料补齐事件")
    void shouldPublishWhenRequiredMaterialsCompleted() {
        when(fileMapper.selectList(any())).thenReturn(List.of(file(11L, 1, 0)), List.of(file(11L, 1, 1)),
                List.of(file(11L, 1, 1)));
        lenient().when(fileMapper.updateById(any(BizProjectFile.class))).thenReturn(1);

        ProjectMaterialVO vo = service.markUploaded(1L, 11L, true);

        assertThat(vo.isCompleted()).isTrue();
        assertThat(project.getMaterialCompleteness()).isEqualTo(100);
        verify(projectMapper).update(any(), any());
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(captor.capture());
        ProjectDataReadyEvent event = (ProjectDataReadyEvent) captor.getValue();
        assertThat(event.eventType()).isEqualTo(ProjectDataReadyEvent.MATERIAL_READY);
        assertThat(event.projectId()).isEqualTo(1L);
        assertThat(event.eventKey()).startsWith("PROJECT-1-");
    }

    @Test
    @DisplayName("材料已补齐后再次操作不重复发布事件")
    void shouldNotPublishWhenAlreadyCompleted() {
        when(fileMapper.selectList(any())).thenReturn(List.of(file(11L, 1, 1)));
        lenient().when(fileMapper.updateById(any(BizProjectFile.class))).thenReturn(1);

        ProjectMaterialVO vo = service.markUploaded(1L, 11L, true);

        assertThat(vo.isCompleted()).isTrue();
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("没有必传材料时不算补齐，不发布事件")
    void shouldNotPublishWithoutRequiredMaterials() {
        when(fileMapper.selectList(any())).thenReturn(List.of(file(11L, 0, 1)));
        lenient().when(fileMapper.insert(any(BizProjectFile.class))).thenReturn(1);
        lenient().when(fileMapper.selectCount(any())).thenReturn(1L);

        ProjectMaterialVO vo = service.add(1L, "申报材料.pdf", "1.2 MB", 0);

        assertThat(vo.isCompleted()).isFalse();
        assertThat(vo.getRequiredCount()).isZero();
        assertThat(project.getMaterialCompleteness()).isNull();
        verify(projectMapper).update(any(), any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("补齐后撤销上传不发布事件（只处理未补齐转为补齐）")
    void shouldNotPublishWhenBecomesIncomplete() {
        when(fileMapper.selectList(any())).thenReturn(List.of(file(11L, 1, 1)), List.of(file(11L, 1, 0)),
                List.of(file(11L, 1, 0)));
        lenient().when(fileMapper.updateById(any(BizProjectFile.class))).thenReturn(1);

        ProjectMaterialVO vo = service.markUploaded(1L, 11L, false);

        assertThat(vo.isCompleted()).isFalse();
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("项目不存在时拒绝登记材料")
    void shouldRejectUnknownProject() {
        assertThatThrownBy(() -> service.add(99L, "材料.pdf", "1 MB", 1))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("项目不存在");
    }

    @Test
    @DisplayName("新增必传材料且未上传时保持未补齐")
    void shouldStayIncompleteWhenNewRequiredFileAdded() {
        when(fileMapper.selectList(any())).thenReturn(List.of(file(11L, 1, 1)), List.of(file(11L, 1, 1), file(12L, 1, 0)),
                List.of(file(11L, 1, 1), file(12L, 1, 0)));
        lenient().when(fileMapper.insert(any(BizProjectFile.class))).thenReturn(1);
        lenient().when(fileMapper.selectCount(any())).thenReturn(2L);

        ProjectMaterialVO vo = service.add(1L, "批复文件.pdf", "3 MB", 1);

        assertThat(vo.isCompleted()).isFalse();
        assertThat(vo.getRequiredCount()).isEqualTo(2);
        assertThat(vo.getUploadedRequiredCount()).isEqualTo(1);
        verify(eventPublisher, never()).publishEvent(any());
    }

    private BizProject project() {
        BizProject project = new BizProject();
        project.setId(1L);
        project.setProjectName("材料补齐验证项目");
        return project;
    }

    private BizProjectFile file(Long id, int required, int uploaded) {
        BizProjectFile file = new BizProjectFile();
        file.setId(id);
        file.setProjectId(1L);
        file.setFileName("材料" + id + ".pdf");
        file.setFileSize("1 MB");
        file.setRequiredFlag(required);
        file.setUploadedFlag(uploaded);
        file.setSort(0);
        return file;
    }
}
