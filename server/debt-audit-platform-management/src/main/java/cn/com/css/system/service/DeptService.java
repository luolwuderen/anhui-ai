package cn.com.css.system.service;

import cn.com.css.system.dto.DeptOverviewVO;
import cn.com.css.system.dto.DeptRequest;
import cn.com.css.system.dto.DeptSealLogVO;
import cn.com.css.system.entity.SysDept;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 组织机构（机关 → 部门 → 账号）：机关可挂下级机关与部门，部门下只维护账号。
 */
public interface DeptService {

    public static final String TYPE_ORG = "ORG";

    public static final String TYPE_DEPT = "DEPT";

    /** 印章文件：物理路径 + 原始相对路径（用于推断扩展名）。 */
    public record SealFile(java.nio.file.Path path, String relative) {
    }

    List<SysDept> list();

    /**
     * 组织机构概览：带直接账号数与含下级账号数，树与部门表共用一次返回。
     */
    List<DeptOverviewVO> overview();

    Long create(DeptRequest request);

    void update(Long id, DeptRequest request);

    void changeStatus(Long id, Integer status);

    void delete(Long id);

    /**
     * 上传部门印章：文件落到文件系统，库中仅存相对路径；替换时清理旧文件。
     */
    String uploadSeal(Long id, MultipartFile file);

    /**
     * 读取部门印章文件，供鉴权接口输出。
     */
    SealFile readSeal(Long id);

    /** 最近的印章变更记录（原型查看弹窗展示最近 3 条）。 */
    List<DeptSealLogVO> listSealLogs(Long id);

    void removeSeal(Long id);
}
