package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.com.css.biz.dto.SyncLogItemVO;
import cn.com.css.biz.entity.BizSyncLogItem;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BizSyncLogItemMapper extends BaseMapper<BizSyncLogItem> {

    IPage<SyncLogItemVO> selectItemPage(Page<SyncLogItemVO> page,
                                        @Param("keyword") String keyword,
                                        @Param("batch") String batch,
                                        @Param("direction") String direction,
                                        @Param("status") String status);

    List<String> selectBatches();
}
