-- 任务执行监控并入任务管理：原「执行任务列表」作为任务管理的二级菜单，与「任务列表」同级
-- 可重复执行：按固定 ID 更新/删除，重复执行无副作用
UPDATE sys_menu
SET parent_id = 10,
    name = '任务执行监控',
    sort = 2
WHERE id = 13;

-- 原「任务执行监控」一级目录已无子节点，清理其角色授权与目录本身
DELETE FROM sys_role_menu WHERE menu_id = 12;
DELETE FROM sys_menu WHERE id = 12;
