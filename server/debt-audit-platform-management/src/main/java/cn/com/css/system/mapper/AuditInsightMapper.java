package cn.com.css.system.mapper;

import cn.com.css.system.dto.AuditHashRowVO;
import cn.com.css.system.dto.AuditHourRowVO;
import cn.com.css.system.dto.AuditInsightQuery;
import cn.com.css.system.dto.AuditObjectRiskVO;
import cn.com.css.system.dto.AuditObjectRowVO;
import cn.com.css.system.dto.AuditOperatorHourRowVO;
import cn.com.css.system.dto.AuditOperatorModuleRowVO;
import cn.com.css.system.dto.AuditOperatorProfileRowVO;
import cn.com.css.system.dto.AuditSessionIpVO;
import cn.com.css.system.dto.AuditSummaryVO;
import cn.com.css.system.dto.WorkbenchDayCountVO;
import cn.com.css.system.dto.WorkbenchKVVO;
import cn.com.css.system.entity.SysAuditLog;
import cn.com.css.system.entity.SysLoginLog;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 审计工作台聚合查询：只读 sys_audit_log 与 sys_login_log，条件为空时由服务层传 null。
 */
public interface AuditInsightMapper {

    AuditSummaryVO selectSummary(@Param("query") AuditInsightQuery query);

    List<WorkbenchDayCountVO> selectDaily(@Param("query") AuditInsightQuery query);

    List<AuditHourRowVO> selectHourly(@Param("query") AuditInsightQuery query);

    List<WorkbenchKVVO> selectModuleStats(@Param("query") AuditInsightQuery query, @Param("limit") int limit);

    List<WorkbenchKVVO> selectOperatorTop(@Param("query") AuditInsightQuery query, @Param("limit") int limit);

    List<String> selectModules();

    long countAll();

    List<AuditHashRowVO> selectHashRows(@Param("limit") int limit);

    SysAuditLog selectLog(@Param("id") Long id);

    AuditHashRowVO selectPrev(@Param("id") Long id);

    AuditHashRowVO selectNext(@Param("id") Long id);

    List<SysAuditLog> selectRows(@Param("query") AuditInsightQuery query, @Param("limit") int limit);

    List<WorkbenchKVVO> selectFailedLoginTop(@Param("start") LocalDateTime start,
                                             @Param("end") LocalDateTime end,
                                             @Param("limit") int limit);

    long countFailedLogin(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    List<WorkbenchKVVO> selectDeniedGrantTop(@Param("query") AuditInsightQuery query, @Param("limit") int limit);

    List<WorkbenchKVVO> selectNightOperatorTop(@Param("query") AuditInsightQuery query, @Param("limit") int limit);

    /**
     * 指定账号的操作日志：行为时间线要求账号精确匹配，不复用检索条件的模糊匹配。
     */
    List<SysAuditLog> selectUserRows(@Param("username") String username,
                                     @Param("start") LocalDateTime start,
                                     @Param("end") LocalDateTime end,
                                     @Param("limit") int limit);

    List<SysLoginLog> selectLoginEvents(@Param("start") LocalDateTime start,
                                        @Param("end") LocalDateTime end,
                                        @Param("username") String username,
                                        @Param("limit") int limit);

    long countLogin(@Param("start") LocalDateTime start,
                    @Param("end") LocalDateTime end,
                    @Param("username") String username);

    long countLoginFailed(@Param("start") LocalDateTime start,
                          @Param("end") LocalDateTime end,
                          @Param("username") String username);

    long countActiveSessions(@Param("username") String username);

    List<AuditSessionIpVO> selectActiveSessionIps(@Param("username") String username, @Param("limit") int limit);

    /**
     * 审计对象聚合：按模块 + 操作对象分组，对象为空的历史记录不计入。
     */
    List<AuditObjectRowVO> selectObjectRows(@Param("keyword") String keyword,
                                            @Param("start") LocalDateTime start,
                                            @Param("end") LocalDateTime end,
                                            @Param("limit") int limit);

    AuditObjectRowVO selectObjectSummary(@Param("module") String module,
                                         @Param("target") String target,
                                         @Param("start") LocalDateTime start,
                                         @Param("end") LocalDateTime end);

    /**
     * 指定对象的操作明细：模块与对象精确匹配，按发生时间倒序。
     */
    List<SysAuditLog> selectObjectEvents(@Param("module") String module,
                                         @Param("target") String target,
                                         @Param("start") LocalDateTime start,
                                         @Param("end") LocalDateTime end,
                                         @Param("limit") int limit);

    /**
     * 对象风险画像候选集：在对象聚合基础上补充夜间操作数与越权授予被拒数；
     * 按操作次数取候选池，风险分由服务层计算后重排。
     */
    List<AuditObjectRiskVO> selectObjectRiskRows(@Param("keyword") String keyword,
                                                 @Param("start") LocalDateTime start,
                                                 @Param("end") LocalDateTime end,
                                                 @Param("nightStart") int nightStart,
                                                 @Param("nightEnd") int nightEnd,
                                                 @Param("limit") int limit);

    /**
     * 操作人基线候选集：按账号聚合操作量、失败、夜间与越权授予被拒数；
     * 偏离分由服务层结合区间整体基线计算后重排。
     */
    List<AuditOperatorProfileRowVO> selectOperatorProfileRows(@Param("query") AuditInsightQuery query,
                                                              @Param("nightStart") int nightStart,
                                                              @Param("nightEnd") int nightEnd,
                                                              @Param("limit") int limit);

    /**
     * 候选账号的分时聚合：用于归纳常用时段，只查候选账号避免全表分组。
     */
    List<AuditOperatorHourRowVO> selectOperatorHourRows(@Param("query") AuditInsightQuery query,
                                                        @Param("usernames") List<String> usernames);

    /**
     * 候选账号的分模块聚合：用于归纳主要操作模块与集中度。
     */
    List<AuditOperatorModuleRowVO> selectOperatorModuleRows(@Param("query") AuditInsightQuery query,
                                                            @Param("usernames") List<String> usernames);

    String selectUsernameById(@Param("id") Long id);
}
