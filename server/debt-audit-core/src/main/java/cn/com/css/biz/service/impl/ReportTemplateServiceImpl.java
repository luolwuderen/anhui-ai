package cn.com.css.biz.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.ReportTemplateCreateRequest;
import cn.com.css.biz.dto.ReportTemplateRenameRequest;
import cn.com.css.biz.dto.ReportTemplateSaveRequest;
import cn.com.css.biz.dto.ReportTemplateVO;
import cn.com.css.biz.dto.ReportTemplateVersionVO;
import cn.com.css.biz.entity.BizReportTemplate;
import cn.com.css.biz.entity.BizReportTemplateVersion;
import cn.com.css.biz.mapper.BizReportTemplateMapper;
import cn.com.css.biz.mapper.BizReportTemplateVersionMapper;
import cn.com.css.biz.service.ReportHtmlRenderer;
import cn.com.css.biz.service.ReportTemplateService;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ReportTemplateServiceImpl implements ReportTemplateService {

    private final BizReportTemplateMapper templateMapper;
    private final BizReportTemplateVersionMapper versionMapper;

    @Override
    public List<ReportTemplateVO> list() {
        return templateMapper.selectList(new LambdaQueryWrapper<BizReportTemplate>()
                        .orderByAsc(BizReportTemplate::getId))
                .stream().map(this::toVO).toList();
    }

    @Override
    public ReportTemplateVO detail(Long id) {
        BizReportTemplate template = require(id);
        ReportTemplateVO vo = toVO(template);
        vo.setContentHtml(template.getContentHtml());
        vo.setConfigJson(template.getConfigJson());
        return vo;
    }

    @Transactional
    @Override
    public ReportTemplateVO create(ReportTemplateCreateRequest request) {
        if (request == null || request.getName() == null || request.getName().isBlank()) {
            throw new BizException("请填写模板名称");
        }
        String name = request.getName().trim();
        ensureNameAvailable(name, null);
        LoginUser user = CurrentUserHolder.get();
        String operator = displayName(user);
        BizReportTemplate template = new BizReportTemplate();
        template.setName(name);
        template.setVersion("V1.0");
        template.setContentHtml(request.getContentHtml() == null ? "" : request.getContentHtml());
        template.setConfigJson(request.getConfigJson());
        template.setStatus(1);
        template.setCreatedBy(operator);
        template.setUpdatedBy(operator);
        template.setCreateTime(LocalDateTime.now());
        template.setUpdateTime(LocalDateTime.now());
        templateMapper.insert(template);
        saveVersion(template, "V1.0", "创建模板");
        return detail(template.getId());
    }

    @Transactional
    @Override
    public ReportTemplateVO rename(Long id, ReportTemplateRenameRequest request) {
        if (request == null || request.getName() == null || request.getName().isBlank()) {
            throw new BizException("请填写模板名称");
        }
        BizReportTemplate template = require(id);
        String name = request.getName().trim();
        ensureNameAvailable(name, id);
        template.setName(name);
        template.setUpdatedBy(displayName(CurrentUserHolder.get()));
        template.setUpdateTime(LocalDateTime.now());
        templateMapper.updateById(template);
        return detail(id);
    }

    @Transactional
    @Override
    public ReportTemplateVO save(Long id, ReportTemplateSaveRequest request) {
        if (request == null || request.getContentHtml() == null || request.getContentHtml().isBlank()) {
            throw new BizException("报告正文不能为空");
        }
        BizReportTemplate template = require(id);
        String nextVersion = bump(template.getVersion());
        template.setVersion(nextVersion);
        template.setContentHtml(request.getContentHtml());
        template.setConfigJson(request.getConfigJson());
        template.setUpdatedBy(displayName(CurrentUserHolder.get()));
        template.setUpdateTime(LocalDateTime.now());
        templateMapper.updateById(template);
        saveVersion(template, nextVersion,
                request.getChangeNote() == null || request.getChangeNote().isBlank()
                        ? "保存模板正文" : request.getChangeNote().trim());
        return detail(id);
    }

    @Override
    public List<ReportTemplateVersionVO> versions(Long id) {
        require(id);
        return versionMapper.selectByTemplate(id).stream().map(this::toVersionVO).toList();
    }

    @Transactional
    @Override
    public ReportTemplateVO rollback(Long id, Long versionId) {
        BizReportTemplate template = require(id);
        BizReportTemplateVersion version = versionMapper.selectById(versionId);
        if (version == null || !id.equals(version.getTemplateId())) {
            throw new BizException("版本快照不存在");
        }
        String nextVersion = bump(template.getVersion());
        template.setVersion(nextVersion);
        template.setContentHtml(version.getContentHtml());
        template.setConfigJson(version.getConfigJson());
        template.setUpdatedBy(displayName(CurrentUserHolder.get()));
        template.setUpdateTime(LocalDateTime.now());
        templateMapper.updateById(template);
        saveVersion(template, nextVersion, "回溯至 " + version.getVersionNo());
        return detail(id);
    }

    @Override
    public String importContent(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择需要导入的模板文件");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        try {
            if (name.endsWith(".docx")) {
                return readDocx(file.getInputStream());
            }
            if (name.endsWith(".doc")) {
                throw new BizException("暂不支持 .doc 旧格式，请另存为 .docx 或 .html 后导入");
            }
            String text = readText(file.getInputStream());
            if (name.endsWith(".html") || name.endsWith(".htm")) {
                return text;
            }
            StringBuilder sb = new StringBuilder();
            for (String line : text.split("\\R")) {
                if (!line.isBlank()) {
                    sb.append("<p>").append(ReportHtmlRenderer.esc(line.trim())).append("</p>");
                }
            }
            return sb.toString();
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("模板文件解析失败：" + e.getMessage());
        }
    }

    private String readDocx(InputStream input) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (XWPFDocument document = new XWPFDocument(input)) {
            for (org.apache.poi.xwpf.usermodel.IBodyElement element : document.getBodyElements()) {
                if (element instanceof XWPFParagraph paragraph) {
                    String text = paragraph.getText();
                    if (text == null || text.isBlank()) {
                        continue;
                    }
                    boolean heading = paragraph.getStyle() != null
                            && paragraph.getStyle().toLowerCase().contains("heading");
                    sb.append(heading ? "<h2>" : "<p>")
                            .append(ReportHtmlRenderer.esc(text.trim()))
                            .append(heading ? "</h2>" : "</p>");
                } else if (element instanceof XWPFTable table) {
                    sb.append("<table>");
                    for (XWPFTableRow row : table.getRows()) {
                        sb.append("<tr>");
                        for (XWPFTableCell cell : row.getTableCells()) {
                            sb.append("<td>").append(ReportHtmlRenderer.esc(cell.getText())).append("</td>");
                        }
                        sb.append("</tr>");
                    }
                    sb.append("</table>");
                }
            }
        }
        return sb.toString();
    }

    private String readText(InputStream input) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }

    private void saveVersion(BizReportTemplate template, String versionNo, String note) {
        BizReportTemplateVersion exists = versionMapper.selectVersion(template.getId(), versionNo);
        LoginUser user = CurrentUserHolder.get();
        BizReportTemplateVersion version = exists == null ? new BizReportTemplateVersion() : exists;
        version.setTemplateId(template.getId());
        version.setVersionNo(versionNo);
        version.setContentHtml(template.getContentHtml());
        version.setConfigJson(template.getConfigJson());
        version.setChangeNote(note);
        version.setCreatedBy(user == null ? "system" : user.getUsername());
        version.setCreatedName(displayName(user));
        if (version.getId() == null) {
            version.setCreateTime(LocalDateTime.now());
            versionMapper.insert(version);
        } else {
            versionMapper.updateById(version);
        }
    }

    private void ensureNameAvailable(String name, Long excludeId) {
        List<BizReportTemplate> rows = templateMapper.selectList(new LambdaQueryWrapper<BizReportTemplate>()
                .eq(BizReportTemplate::getName, name));
        boolean conflict = rows.stream().anyMatch(row -> !row.getId().equals(excludeId));
        if (conflict) {
            throw new BizException("模板名称已存在，请更换名称");
        }
    }

    private String bump(String version) {
        if (version == null || !version.startsWith("V") || !version.contains(".")) {
            return "V1.1";
        }
        String[] parts = version.substring(1).split("\\.");
        try {
            int major = Integer.parseInt(parts[0]);
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            return "V" + major + "." + (minor + 1);
        } catch (NumberFormatException e) {
            return "V1.1";
        }
    }

    private BizReportTemplate require(Long id) {
        BizReportTemplate template = templateMapper.selectById(id);
        if (template == null) {
            throw new BizException("报告模板不存在");
        }
        return template;
    }

    private ReportTemplateVO toVO(BizReportTemplate template) {
        ReportTemplateVO vo = new ReportTemplateVO();
        BeanUtils.copyProperties(template, vo);
        return vo;
    }

    private ReportTemplateVersionVO toVersionVO(BizReportTemplateVersion version) {
        ReportTemplateVersionVO vo = new ReportTemplateVersionVO();
        BeanUtils.copyProperties(version, vo);
        return vo;
    }

    private String displayName(LoginUser user) {
        if (user == null) {
            return "系统";
        }
        return user.getRealName() == null || user.getRealName().isBlank()
                ? user.getUsername() : user.getRealName();
    }
}
