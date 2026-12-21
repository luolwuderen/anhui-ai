package cn.com.css.system.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.dto.ReleaseOverviewVO;
import cn.com.css.system.dto.ReleasePublishRequest;
import cn.com.css.system.entity.SysBackupRecord;
import cn.com.css.system.entity.SysReleaseRecord;
import cn.com.css.system.mapper.SysBackupRecordMapper;
import cn.com.css.system.mapper.SysReleaseRecordMapper;
import cn.com.css.system.service.ReleaseService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * {@link ReleaseService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class ReleaseServiceImpl implements ReleaseService {


    private static final String DEFAULT_LOCATION = "政务云内网存储 + 异地灾备";
    private static final DateTimeFormatter BACKUP_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final int MAX_PAGE_SIZE = 200;

    private final SysReleaseRecordMapper releaseMapper;
    private final SysBackupRecordMapper backupMapper;

    @Override
    public ReleaseOverviewVO overview() {
        List<SysReleaseRecord> releases = releaseMapper.selectList(new LambdaQueryWrapper<SysReleaseRecord>()
                .orderByDesc(SysReleaseRecord::getId));
        ReleaseOverviewVO vo = new ReleaseOverviewVO();
        vo.setReleaseCount(releases.size());
        long success = releases.stream().filter(row -> STATUS_SUCCESS.equals(row.getStatus())).count();
        vo.setSuccessRate(releases.isEmpty() ? 0D : Math.round(success * 1000D / releases.size()) / 10D);
        vo.setRollbackableCount(Math.max(success - 1, 0));
        releases.stream()
                .filter(row -> STATUS_SUCCESS.equals(row.getStatus()))
                .findFirst()
                .ifPresent(row -> {
                    vo.setCurrentVersion(row.getVersion());
                    vo.setCurrentEnv(row.getEnv());
                    vo.setPublisher(row.getPublisher());
                    vo.setPublishTime(row.getPublishTime());
                });
        vo.setBackupCount(backupMapper.selectCount(new LambdaQueryWrapper<SysBackupRecord>()));
        return vo;
    }

    @Override
    public PageResult<SysReleaseRecord> pageReleases(PageQuery query, String keyword, String status) {
        long pageSize = Math.min(query.safePageSize(), MAX_PAGE_SIZE);
        IPage<SysReleaseRecord> page = releaseMapper.selectPage(
                new Page<>(query.safePageNum(), pageSize),
                new LambdaQueryWrapper<SysReleaseRecord>()
                        .and(StringUtils.hasText(keyword), wrapper -> wrapper
                                .like(SysReleaseRecord::getVersion, keyword)
                                .or()
                                .like(SysReleaseRecord::getContent, keyword))
                        .eq(StringUtils.hasText(status), SysReleaseRecord::getStatus, status)
                        .orderByDesc(SysReleaseRecord::getId));
        return PageResult.of(page.getTotal(), page.getRecords());
    }

    @Override
    public List<SysBackupRecord> backups() {
        return backupMapper.selectList(new LambdaQueryWrapper<SysBackupRecord>()
                .orderByDesc(SysBackupRecord::getId)
                .last("limit 50"));
    }

    @Transactional
    @Override
    public void publish(ReleasePublishRequest request) {
        String version = request.getVersion() == null ? "" : request.getVersion().trim();
        if (version.isEmpty()) {
            throw new BizException("请填写版本号");
        }
        String content = request.getContent() == null ? "" : request.getContent().trim();
        if (content.isEmpty()) {
            throw new BizException("请填写变更内容");
        }
        Long exists = releaseMapper.selectCount(new LambdaQueryWrapper<SysReleaseRecord>()
                .eq(SysReleaseRecord::getVersion, version));
        if (exists != null && exists > 0) {
            throw new BizException("版本号 " + version + " 已存在");
        }
        SysReleaseRecord record = new SysReleaseRecord();
        record.setVersion(version);
        record.setEnv(StringUtils.hasText(request.getEnv()) ? request.getEnv().trim() : "生产");
        record.setContent(content);
        record.setPublisher(currentOperator());
        record.setStatus(STATUS_PENDING);
        record.setCreateTime(LocalDateTime.now());
        releaseMapper.insert(record);
    }

    @Transactional
    @Override
    public void rollback(String version) {
        String target = version == null ? "" : version.trim();
        if (target.isEmpty()) {
            throw new BizException("请选择回滚目标版本");
        }
        Long exists = releaseMapper.selectCount(new LambdaQueryWrapper<SysReleaseRecord>()
                .eq(SysReleaseRecord::getVersion, target)
                .eq(SysReleaseRecord::getStatus, STATUS_SUCCESS));
        if (exists == null || exists == 0) {
            throw new BizException("目标版本不存在或未成功发布，无法回滚");
        }
        SysReleaseRecord record = new SysReleaseRecord();
        record.setVersion("回滚-" + target);
        record.setEnv("生产");
        record.setContent("按回滚点恢复至 " + target + "，当前版本停用");
        record.setPublisher(currentOperator());
        record.setRollbackFrom(target);
        record.setStatus(STATUS_PENDING);
        record.setCreateTime(LocalDateTime.now());
        releaseMapper.insert(record);
    }

    @Transactional
    @Override
    public void backupNow() {
        SysBackupRecord record = new SysBackupRecord();
        record.setBackupTime(LocalDateTime.now());
        record.setType("全量");
        record.setSize("—");
        record.setDuration("—");
        record.setStatus(STATUS_RUNNING);
        record.setLocation(DEFAULT_LOCATION);
        record.setOperator(currentOperator());
        record.setRemark("手动发起，等待运维执行并回填结果");
        record.setCreateTime(LocalDateTime.now());
        backupMapper.insert(record);
    }

    @Transactional
    @Override
    public void restore(Long backupId) {
        SysBackupRecord backup = backupId == null ? null : backupMapper.selectById(backupId);
        if (backup == null) {
            throw new BizException("备份记录不存在");
        }
        if (!STATUS_SUCCESS.equals(backup.getStatus())) {
            throw new BizException("仅支持使用成功的备份进行恢复");
        }
        SysBackupRecord record = new SysBackupRecord();
        record.setBackupTime(LocalDateTime.now());
        record.setType("恢复");
        record.setSize(backup.getSize());
        record.setDuration("—");
        record.setStatus(STATUS_RUNNING);
        record.setLocation(backup.getLocation());
        record.setOperator(currentOperator());
        record.setRemark("按 " + backup.getBackupTime().format(BACKUP_STAMP) + " 备份点恢复，等待安全管理员复核");
        record.setCreateTime(LocalDateTime.now());
        backupMapper.insert(record);
    }

    private String currentOperator() {
        try {
            LoginUser user = CurrentUserHolder.get();
            return user == null ? "system" : user.getUsername();
        } catch (Exception ignored) {
            return "system";
        }
    }
}
