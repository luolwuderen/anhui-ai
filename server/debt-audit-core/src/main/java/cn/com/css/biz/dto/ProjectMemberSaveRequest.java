package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

/**
 * 覆盖保存项目成员：members 为最终成员全集，空列表表示清空。
 */
@Data
public class ProjectMemberSaveRequest {

    private List<Item> members;

    @Data
    public static class Item {
        private Long userId;
        private String memberRole;
    }
}
