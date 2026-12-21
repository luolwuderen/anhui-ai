package cn.com.css.system.service.impl;

import cn.com.css.system.dto.MenuPermAuditVO;
import cn.com.css.system.entity.SysMenu;
import cn.com.css.system.mapper.SysMenuMapper;
import cn.com.css.system.service.MenuPermAuditService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.lang.reflect.AnnotatedElement;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@link MenuPermAuditService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class MenuPermAuditServiceImpl implements MenuPermAuditService {

    private static final Pattern AUTHORITY = Pattern.compile("has(?:Any)?Authority\\(([^)]*)\\)");
    private static final Pattern QUOTED = Pattern.compile("'([^']+)'");

    private final SysMenuMapper menuMapper;
    private final RequestMappingHandlerMapping handlerMapping;

    @Override
    public MenuPermAuditVO audit() {
        Set<String> codePerms = new TreeSet<>();
        handlerMapping.getHandlerMethods().values().forEach(handler -> {
            collect(handler.getMethod(), codePerms);
            collect(handler.getBeanType(), codePerms);
        });

        Set<String> menuPerms = new TreeSet<>();
        menuMapper.selectList(new LambdaQueryWrapper<SysMenu>().isNotNull(SysMenu::getPerm))
                .forEach(menu -> {
                    if (StringUtils.hasText(menu.getPerm())) {
                        menuPerms.add(menu.getPerm().trim());
                    }
                });

        MenuPermAuditVO result = new MenuPermAuditVO();
        result.setMissingInMenu(codePerms.stream().filter(perm -> !menuPerms.contains(perm)).toList());
        result.setUnusedInMenu(menuPerms.stream().filter(perm -> !codePerms.contains(perm)).toList());
        return result;
    }

    private void collect(AnnotatedElement element, Set<String> target) {
        PreAuthorize annotation = AnnotatedElementUtils.findMergedAnnotation(element, PreAuthorize.class);
        if (annotation == null) {
            return;
        }
        Matcher authority = AUTHORITY.matcher(annotation.value());
        while (authority.find()) {
            Matcher quoted = QUOTED.matcher(authority.group(1));
            while (quoted.find()) {
                target.add(quoted.group(1));
            }
        }
    }
}
