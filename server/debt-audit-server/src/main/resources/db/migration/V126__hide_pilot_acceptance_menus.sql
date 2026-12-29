-- ============================================================
-- V126：隐藏「试点与质量」「验收管理」两个一级菜单组
-- 口径：父菜单 70/80 与其页面子节点 71/72/81/82 一并置为不可见。
--   菜单查询按节点自身 visible 过滤；若只隐藏父节点，
--   子页面会作为孤立根节点出现在左侧导航。
--   按钮权限节点 7101-7105、7201-7202、8101-8102、8201-8202
--   初始 visible=0，无需重复更新。
--   status、角色授权、页面、接口与权限标识均保留，便于后续恢复。
-- 说明：UPDATE 带 ID + 路径校验，天然幂等，可重复执行。
-- ============================================================

UPDATE sys_menu
SET visible = 0
WHERE visible = 1
  AND (
    (id = 70 AND parent_id = 0 AND path = '/pilot-root')
    OR (id = 71 AND parent_id = 70 AND path = '/pilot')
    OR (id = 72 AND parent_id = 70 AND path = '/pilot/sample')
    OR (id = 80 AND parent_id = 0 AND path = '/acceptance-root')
    OR (id = 81 AND parent_id = 80 AND path = '/acceptance/compliance')
    OR (id = 82 AND parent_id = 80 AND path = '/acceptance/cases')
  );
