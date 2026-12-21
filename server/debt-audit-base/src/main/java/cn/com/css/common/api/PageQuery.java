package cn.com.css.common.api;

import lombok.Data;

@Data
public class PageQuery {

    private long pageNum = 1;
    private long pageSize = 10;

    public long safePageNum() {
        return pageNum < 1 ? 1 : pageNum;
    }

    public long safePageSize() {
        if (pageSize < 1) {
            return 10;
        }
        return Math.min(pageSize, 200);
    }
}
