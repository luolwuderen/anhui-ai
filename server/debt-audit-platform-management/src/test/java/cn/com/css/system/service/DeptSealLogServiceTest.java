package cn.com.css.system.service;

import cn.com.css.auth.LoginUser;
import cn.com.css.system.dto.DeptSealLogVO;
import cn.com.css.system.entity.SysDept;
import cn.com.css.system.entity.SysDeptSealLog;
import cn.com.css.system.mapper.SysDeptMapper;
import cn.com.css.system.mapper.SysDeptSealLogMapper;
import cn.com.css.system.mapper.SysUserMapper;
import cn.com.css.system.service.impl.DeptServiceImpl;
import cn.com.css.system.storage.FileStorageService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeptSealLogServiceTest {

    @Mock private SysDeptMapper deptMapper;
    @Mock private SysUserMapper userMapper;
    @Mock private SysDeptSealLogMapper sealLogMapper;
    @Mock private FileStorageService storage;

    private DeptService deptService;

    @BeforeEach
    void setUp() {
        initTableInfo(SysDept.class);
        initTableInfo(SysDeptSealLog.class);
        deptService = new DeptServiceImpl(deptMapper, userMapper, sealLogMapper, storage);

        LoginUser user = new LoginUser(1L, "admin", "张伟", 3L, List.of("SYS_ADMIN"), List.of());
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(user, null));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void uploadFirstSealWritesUploadLog() {
        SysDept dept = dept("");
        when(deptMapper.selectById(3L)).thenReturn(dept);
        when(storage.save(any(), any())).thenReturn("dept-seal/202612/a.png");
        MockMultipartFile file = new MockMultipartFile(
                "file", "seal.png", "image/png", new byte[]{1, 2});

        deptService.uploadSeal(3L, file);

        SysDeptSealLog log = captureLog();
        assertThat(log.getDeptId()).isEqualTo(3L);
        assertThat(log.getAction()).isEqualTo("UPLOAD");
        assertThat(log.getOperatorId()).isEqualTo(1L);
        assertThat(log.getOperatorName()).isEqualTo("张伟");
    }

    @Test
    void replaceAndRemoveWriteDistinctActions() {
        SysDept dept = dept("dept-seal/old.png");
        when(deptMapper.selectById(3L)).thenReturn(dept);
        when(storage.save(any(), any())).thenReturn("dept-seal/202612/new.png");
        MockMultipartFile file = new MockMultipartFile(
                "file", "seal.jpg", "image/jpeg", new byte[]{1, 2});

        deptService.uploadSeal(3L, file);
        assertThat(captureLog().getAction()).isEqualTo("REPLACE");

        deptService.removeSeal(3L);
        assertThat(captureLog().getAction()).isEqualTo("REMOVE");
    }

    @Test
    void listSealLogsMapsLatestRows() {
        SysDept dept = dept("dept-seal/old.png");
        when(deptMapper.selectById(3L)).thenReturn(dept);
        SysDeptSealLog row = new SysDeptSealLog();
        row.setId(9L);
        row.setDeptId(3L);
        row.setAction("REMOVE");
        row.setOperatorName("张伟");
        when(sealLogMapper.selectList(any())).thenReturn(List.of(row));

        List<DeptSealLogVO> result = deptService.listSealLogs(3L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getAction()).isEqualTo("REMOVE");
        assertThat(result.get(0).getOperatorName()).isEqualTo("张伟");
    }

    private SysDept dept(String sealUrl) {
        SysDept dept = new SysDept();
        dept.setId(3L);
        dept.setName("评审中心");
        dept.setSealUrl(sealUrl);
        return dept;
    }

    private SysDeptSealLog captureLog() {
        ArgumentCaptor<SysDeptSealLog> captor = ArgumentCaptor.forClass(SysDeptSealLog.class);
        verify(sealLogMapper, atLeastOnce()).insert(captor.capture());
        List<SysDeptSealLog> all = captor.getAllValues();
        return all.get(all.size() - 1);
    }

    private void initTableInfo(Class<?> entityClass) {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, entityClass);
    }
}
