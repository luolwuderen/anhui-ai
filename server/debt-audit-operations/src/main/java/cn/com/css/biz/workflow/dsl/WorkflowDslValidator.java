package cn.com.css.biz.workflow.dsl;

import cn.com.css.biz.rule.ExpressionException;
import cn.com.css.biz.rule.RuleExpressionEngine;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 编排 DSL v2 校验器：唯一 ID、入口/出口、可达性、无环、条件分支、
 * 并行汇聚、子流程引用与深度、失败策略枚举。
 */
@Component
@RequiredArgsConstructor
public class WorkflowDslValidator {

    public static final int MAX_NODES = 200;
    public static final int MAX_EDGES = 500;
    public static final int MAX_SUBFLOW_DEPTH = 5;
    public static final int MAX_RETRIES = 10;

    private static final Set<String> COND_MODES = Set.of("exclusive", "multi");

    private final RuleExpressionEngine expressionEngine;

    public WorkflowValidation validate(WorkflowDefinition definition, Long currentWorkflowId,
                                       WorkflowLookup lookup) {
        List<WorkflowIssue> issues = new ArrayList<>();
        List<WorkflowNode> nodes = definition == null || definition.getNodes() == null
                ? List.of() : definition.getNodes();
        List<WorkflowEdge> edges = definition == null || definition.getEdges() == null
                ? List.of() : definition.getEdges();

        if (nodes.isEmpty()) {
            issues.add(WorkflowIssue.error("DSL_NODES_EMPTY", "流程至少需要一个节点", null));
            return result(issues, List.of(), 0, edges.size());
        }
        if (nodes.size() > MAX_NODES) {
            issues.add(WorkflowIssue.error("DSL_NODE_LIMIT",
                    "节点数量不能超过 " + MAX_NODES + " 个，当前 " + nodes.size() + " 个", null));
        }
        if (edges.size() > MAX_EDGES) {
            issues.add(WorkflowIssue.error("DSL_EDGE_LIMIT",
                    "连线数量不能超过 " + MAX_EDGES + " 条，当前 " + edges.size() + " 条", null));
        }
        String strategy = definition == null ? null : definition.getFailStrategy();
        if (strategy != null && !strategy.isBlank() && WorkflowFailStrategy.parse(strategy, null) == null) {
            issues.add(WorkflowIssue.error("DSL_FAIL_STRATEGY",
                    "流程失败策略仅支持 ABORT/RETRY/SKIP/CONTINUE，当前为：" + strategy, null));
        }

        Map<String, WorkflowNode> nodeMap = new LinkedHashMap<>();
        for (WorkflowNode node : nodes) {
            if (node == null) {
                issues.add(WorkflowIssue.error("DSL_NODE_EMPTY", "节点列表存在空节点", null));
                continue;
            }
            String id = trim(node.getId());
            if (id == null) {
                issues.add(WorkflowIssue.error("DSL_NODE_ID_BLANK", "存在节点缺少节点 ID", null));
                continue;
            }
            if (nodeMap.putIfAbsent(id, node) != null) {
                issues.add(WorkflowIssue.error("DSL_NODE_ID_DUPLICATE", "节点 ID 重复：" + id, id));
            }
            String type = trim(node.getType());
            if (type == null || !WorkflowNodeTypes.ALL.contains(type)) {
                issues.add(WorkflowIssue.error("DSL_NODE_TYPE_UNKNOWN",
                        "节点「" + label(node) + "」类型不受支持：" + node.getType(), id));
            }
            if (node.getFailStrategy() != null && !node.getFailStrategy().isBlank()
                    && WorkflowFailStrategy.parse(node.getFailStrategy(), null) == null) {
                issues.add(WorkflowIssue.error("DSL_NODE_FAIL_STRATEGY",
                        "节点「" + label(node) + "」失败策略仅支持 ABORT/RETRY/SKIP/CONTINUE", id));
            }
            Object retries = node.getConfig() == null ? null : node.getConfig().get("maxRetries");
            if (retries != null) {
                boolean legal = retries instanceof Number number
                        && number.intValue() >= 0 && number.intValue() <= MAX_RETRIES;
                if (!legal) {
                    issues.add(WorkflowIssue.error("DSL_NODE_RETRY_LIMIT",
                            "节点「" + label(node) + "」重试次数需为 0-" + MAX_RETRIES + " 的整数", id));
                }
            }
        }

        List<WorkflowEdge> validEdges = new ArrayList<>();
        Set<String> edgeKeys = new HashSet<>();
        for (WorkflowEdge edge : edges) {
            if (edge == null) {
                issues.add(WorkflowIssue.error("DSL_EDGE_EMPTY", "连线列表存在空连线", null));
                continue;
            }
            String from = trim(edge.getFrom());
            String to = trim(edge.getTo());
            if (from == null || to == null) {
                issues.add(WorkflowIssue.error("DSL_EDGE_ENDPOINT_BLANK", "存在连线缺少起点或终点", null));
                continue;
            }
            if (!nodeMap.containsKey(from) || !nodeMap.containsKey(to)) {
                issues.add(WorkflowIssue.error("DSL_EDGE_ENDPOINT_MISSING",
                        "连线 " + from + " → " + to + " 引用了不存在的节点", from));
                continue;
            }
            if (from.equals(to)) {
                issues.add(WorkflowIssue.error("DSL_EDGE_SELF_LOOP",
                        "连线 " + from + " → " + to + " 不能指向自身", from));
                continue;
            }
            String key = key(edge);
            if (!edgeKeys.add(key)) {
                issues.add(WorkflowIssue.error("DSL_EDGE_DUPLICATE",
                        "连线 " + from + " → " + to + " 重复定义", from));
                continue;
            }
            validEdges.add(edge);
        }

        Map<String, List<WorkflowEdge>> outgoing = new LinkedHashMap<>();
        Map<String, List<WorkflowEdge>> incoming = new LinkedHashMap<>();
        Map<String, Integer> outDegree = new HashMap<>();
        Map<String, Integer> inDegree = new HashMap<>();
        for (String id : nodeMap.keySet()) {
            outgoing.put(id, new ArrayList<>());
            incoming.put(id, new ArrayList<>());
            outDegree.put(id, 0);
            inDegree.put(id, 0);
        }
        for (WorkflowEdge edge : validEdges) {
            outgoing.get(edge.getFrom()).add(edge);
            incoming.get(edge.getTo()).add(edge);
            outDegree.merge(edge.getFrom(), 1, Integer::sum);
            inDegree.merge(edge.getTo(), 1, Integer::sum);
        }

        List<String> starts = nodeMap.keySet().stream()
                .filter(id -> inDegree.getOrDefault(id, 0) == 0).toList();
        List<String> ends = nodeMap.keySet().stream()
                .filter(id -> outDegree.getOrDefault(id, 0) == 0).toList();
        if (starts.size() != 1) {
            issues.add(WorkflowIssue.error("DSL_START_COUNT",
                    "流程需且仅需一个入口节点（无入边），当前为 " + starts.size() + " 个：" + starts, null));
        } else {
            WorkflowNode start = nodeMap.get(starts.get(0));
            if (!WorkflowNodeTypes.INPUT.equals(trim(start.getType()))) {
                issues.add(WorkflowIssue.error("DSL_START_TYPE",
                        "入口节点「" + label(start) + "」类型必须为「数据接入(input)」", start.getId()));
            }
        }
        if (ends.size() != 1) {
            issues.add(WorkflowIssue.error("DSL_END_COUNT",
                    "流程需且仅需一个出口节点（无出边），当前为 " + ends.size() + " 个：" + ends, null));
        } else {
            WorkflowNode end = nodeMap.get(ends.get(0));
            if (!WorkflowNodeTypes.OUTPUT.equals(trim(end.getType()))) {
                issues.add(WorkflowIssue.error("DSL_END_TYPE",
                        "出口节点「" + label(end) + "」类型必须为「结果输出(output)」", end.getId()));
            }
        }

        List<String> order = topologicalOrder(nodeMap.keySet(), validEdges);
        if (order.size() < nodeMap.size()) {
            List<String> remaining = nodeMap.keySet().stream()
                    .filter(id -> !order.contains(id)).toList();
            issues.add(WorkflowIssue.error("DSL_CYCLE", "流程存在环路，无法形成有向无环图：" + remaining, null));
        }

        if (starts.size() == 1) {
            Set<String> reachable = walk(starts.get(0), outgoing);
            for (String id : nodeMap.keySet()) {
                if (!reachable.contains(id)) {
                    issues.add(WorkflowIssue.error("DSL_UNREACHABLE_FROM_START",
                            "节点「" + label(nodeMap.get(id)) + "」无法从入口到达", id));
                }
            }
        }
        if (ends.size() == 1) {
            Set<String> canReachEnd = walkBack(ends.get(0), incoming);
            for (String id : nodeMap.keySet()) {
                if (!canReachEnd.contains(id)) {
                    issues.add(WorkflowIssue.error("DSL_UNREACHABLE_TO_END",
                            "节点「" + label(nodeMap.get(id)) + "」无法到达出口", id));
                }
            }
        }

        for (WorkflowNode node : nodeMap.values()) {
            validateNodeRules(node, outgoing.getOrDefault(node.getId(), List.of()),
                    incoming.getOrDefault(node.getId(), List.of()),
                    nodeMap, outgoing, issues);
        }

        Set<Long> chain = new LinkedHashSet<>();
        if (currentWorkflowId != null) {
            chain.add(currentWorkflowId);
        }
        validateSubflowChain(definition, lookup, chain, issues);

        return result(issues, order, nodeMap.size(), validEdges.size());
    }

    private void validateNodeRules(WorkflowNode node, List<WorkflowEdge> outs, List<WorkflowEdge> ins,
                                   Map<String, WorkflowNode> nodeMap,
                                   Map<String, List<WorkflowEdge>> outgoing,
                                   List<WorkflowIssue> issues) {
        String type = trim(node.getType());
        String nodeId = node.getId();
        if (WorkflowNodeTypes.COND.equals(type)) {
            validateCond(node, outs, nodeMap, outgoing, issues);
        } else if (WorkflowNodeTypes.FORK.equals(type)) {
            if (outs.size() < 2) {
                issues.add(WorkflowIssue.error("DSL_FORK_OUT_DEGREE",
                        "并行分支「" + label(node) + "」至少需要 2 条出线，当前 " + outs.size() + " 条", nodeId));
            }
            boolean conditional = outs.stream().anyMatch(edge -> trim(edge.getCondition()) != null);
            if (conditional) {
                issues.add(WorkflowIssue.error("DSL_FORK_CONDITION",
                        "并行分支「" + label(node) + "」的出线不支持条件表达式，请改用条件分支节点", nodeId));
            }
            if (outs.size() >= 2 && !hasCommonJoin(outs, nodeMap, outgoing)) {
                issues.add(WorkflowIssue.error("DSL_FORK_JOIN_MISSING",
                        "并行分支「" + label(node) + "」的各路分支未汇聚到同一个结果聚合节点", nodeId));
            }
        } else if (WorkflowNodeTypes.AGG.equals(type)) {
            if (ins.size() < 2) {
                issues.add(WorkflowIssue.error("DSL_AGG_IN_DEGREE",
                        "结果聚合「" + label(node) + "」至少需要 2 条入线，当前 " + ins.size() + " 条", nodeId));
            }
        } else if (WorkflowNodeTypes.SUBFLOW.equals(type)) {
            if (readWorkflowId(node) == null) {
                issues.add(WorkflowIssue.error("DSL_SUBFLOW_CONFIG_MISSING",
                        "子流程节点「" + label(node) + "」缺少 workflowId 配置", nodeId));
            }
        }
        boolean fanOut = outs.size() >= 2 && !WorkflowNodeTypes.COND.equals(type)
                && !WorkflowNodeTypes.FORK.equals(type);
        if (fanOut && !hasCommonJoin(outs, nodeMap, outgoing)) {
            issues.add(WorkflowIssue.error("DSL_FANOUT_JOIN_MISSING",
                    "节点「" + label(node) + "」分出多路执行但未汇聚到同一个结果聚合节点", nodeId));
        }
    }

    private void validateCond(WorkflowNode node, List<WorkflowEdge> outs,
                              Map<String, WorkflowNode> nodeMap,
                              Map<String, List<WorkflowEdge>> outgoing,
                              List<WorkflowIssue> issues) {
        String nodeId = node.getId();
        if (outs.size() < 2) {
            issues.add(WorkflowIssue.error("DSL_COND_OUT_DEGREE",
                    "条件分支「" + label(node) + "」至少需要 2 条出线，当前 " + outs.size() + " 条", nodeId));
        }
        String mode = condMode(node);
        if (!COND_MODES.contains(mode)) {
            issues.add(WorkflowIssue.error("DSL_COND_MODE",
                    "条件分支「" + label(node) + "」路由模式仅支持 exclusive / multi，当前为：" + mode, nodeId));
        }
        int defaults = 0;
        int conditions = 0;
        for (WorkflowEdge edge : outs) {
            String condition = trim(edge.getCondition());
            if (condition == null) {
                defaults++;
                continue;
            }
            conditions++;
            try {
                expressionEngine.compile(condition);
            } catch (ExpressionException e) {
                issues.add(WorkflowIssue.error("DSL_COND_EXPRESSION",
                        "条件表达式「" + condition + "」不合法：" + e.getMessage(), nodeId));
            }
            if (edge.getTo() == null || !nodeMap.containsKey(edge.getTo())) {
                issues.add(WorkflowIssue.error("DSL_COND_TARGET",
                        "条件表达式「" + condition + "」未指向有效下游节点", nodeId));
            }
        }
        if (defaults > 1) {
            issues.add(WorkflowIssue.error("DSL_COND_MULTIPLE_DEFAULT",
                    "条件分支「" + label(node) + "」最多只能有 1 条默认出线，当前 " + defaults + " 条", nodeId));
        }
        if (conditions == 0) {
            issues.add(WorkflowIssue.error("DSL_COND_NO_CONDITION",
                    "条件分支「" + label(node) + "」至少需要 1 条带条件表达式的出线", nodeId));
        }
        if ("multi".equals(mode) && outs.size() >= 2 && !hasCommonJoin(outs, nodeMap, outgoing)) {
            issues.add(WorkflowIssue.error("DSL_COND_JOIN_MISSING",
                    "多路命中模式的条件分支「" + label(node) + "」各分支未汇聚到同一个结果聚合节点", nodeId));
        }
    }

    private boolean hasCommonJoin(List<WorkflowEdge> outs, Map<String, WorkflowNode> nodeMap,
                                  Map<String, List<WorkflowEdge>> outgoing) {
        Set<String> common = null;
        for (WorkflowEdge edge : outs) {
            Set<String> aggNodes = new LinkedHashSet<>();
            Deque<String> queue = new ArrayDeque<>();
            Set<String> visited = new HashSet<>();
            queue.add(edge.getTo());
            while (!queue.isEmpty()) {
                String current = queue.poll();
                if (!visited.add(current)) {
                    continue;
                }
                WorkflowNode currentNode = nodeMap.get(current);
                if (currentNode == null) {
                    continue;
                }
                if (WorkflowNodeTypes.AGG.equals(trim(currentNode.getType()))) {
                    aggNodes.add(current);
                }
                for (WorkflowEdge next : outgoing.getOrDefault(current, List.of())) {
                    queue.add(next.getTo());
                }
            }
            if (common == null) {
                common = aggNodes;
            } else {
                common.retainAll(aggNodes);
            }
            if (common.isEmpty()) {
                return false;
            }
        }
        return common != null && !common.isEmpty();
    }

    private void validateSubflowChain(WorkflowDefinition definition, WorkflowLookup lookup,
                                      Set<Long> chain, List<WorkflowIssue> issues) {
        if (definition == null || lookup == null) {
            return;
        }
        for (WorkflowNode node : definition.getNodes() == null ? List.<WorkflowNode>of() : definition.getNodes()) {
            if (node == null || !WorkflowNodeTypes.SUBFLOW.equals(trim(node.getType()))) {
                continue;
            }
            Long childId = readWorkflowId(node);
            if (childId == null) {
                continue;
            }
            if (chain.contains(childId)) {
                issues.add(WorkflowIssue.error("DSL_SUBFLOW_CYCLE",
                        "子流程存在循环引用：" + childId, node.getId()));
                continue;
            }
            if (chain.size() - 1 >= MAX_SUBFLOW_DEPTH) {
                issues.add(WorkflowIssue.error("DSL_SUBFLOW_DEPTH",
                        "子流程嵌套深度不能超过 " + MAX_SUBFLOW_DEPTH + " 层", node.getId()));
                continue;
            }
            WorkflowDefinition child = lookup.find(childId);
            if (child == null) {
                issues.add(WorkflowIssue.error("DSL_SUBFLOW_NOT_FOUND",
                        "子流程节点「" + label(node) + "」引用的流程不存在：" + childId, node.getId()));
                continue;
            }
            Set<Long> next = new LinkedHashSet<>(chain);
            next.add(childId);
            validateSubflowChain(child, lookup, next, issues);
        }
    }

    private List<String> topologicalOrder(Set<String> nodeIds, List<WorkflowEdge> edges) {
        Map<String, Integer> inDegree = new HashMap<>();
        Map<String, List<String>> next = new HashMap<>();
        for (String id : nodeIds) {
            inDegree.put(id, 0);
            next.put(id, new ArrayList<>());
        }
        for (WorkflowEdge edge : edges) {
            inDegree.merge(edge.getTo(), 1, Integer::sum);
            next.get(edge.getFrom()).add(edge.getTo());
        }
        Deque<String> queue = new ArrayDeque<>();
        nodeIds.stream().filter(id -> inDegree.get(id) == 0).forEach(queue::add);
        List<String> order = new ArrayList<>();
        while (!queue.isEmpty()) {
            String current = queue.poll();
            order.add(current);
            for (String child : next.get(current)) {
                if (inDegree.merge(child, -1, Integer::sum) == 0) {
                    queue.add(child);
                }
            }
        }
        return order;
    }

    private Set<String> walk(String start, Map<String, List<WorkflowEdge>> outgoing) {
        Set<String> visited = new LinkedHashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(start);
        while (!queue.isEmpty()) {
            String current = queue.poll();
            if (!visited.add(current)) {
                continue;
            }
            for (WorkflowEdge edge : outgoing.getOrDefault(current, List.of())) {
                queue.add(edge.getTo());
            }
        }
        return visited;
    }

    private Set<String> walkBack(String end, Map<String, List<WorkflowEdge>> incoming) {
        Set<String> visited = new LinkedHashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(end);
        while (!queue.isEmpty()) {
            String current = queue.poll();
            if (!visited.add(current)) {
                continue;
            }
            for (WorkflowEdge edge : incoming.getOrDefault(current, List.of())) {
                queue.add(edge.getFrom());
            }
        }
        return visited;
    }

    private WorkflowValidation result(List<WorkflowIssue> issues, List<String> order,
                                      int nodeCount, int edgeCount) {
        WorkflowValidation validation = new WorkflowValidation();
        validation.setIssues(issues);
        validation.setValid(issues.stream().noneMatch(issue -> WorkflowIssue.ERROR.equals(issue.getLevel())));
        validation.setTopologicalOrder(order);
        validation.setNodeCount(nodeCount);
        validation.setEdgeCount(edgeCount);
        return validation;
    }

    public static String condMode(WorkflowNode node) {
        Object mode = node.getConfig() == null ? null : node.getConfig().get("mode");
        if (mode == null || mode.toString().isBlank()) {
            return "exclusive";
        }
        return mode.toString().trim().toLowerCase(Locale.ROOT);
    }

    public static Long readWorkflowId(WorkflowNode node) {
        Object value = node.getConfig() == null ? null : node.getConfig().get("workflowId");
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private static String key(WorkflowEdge edge) {
        return edge.getFrom() + "->" + edge.getTo();
    }

    private static String label(WorkflowNode node) {
        return node.getName() == null || node.getName().isBlank() ? node.getId() : node.getName();
    }

    private static String trim(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
