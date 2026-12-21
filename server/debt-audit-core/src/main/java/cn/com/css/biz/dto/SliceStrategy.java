package cn.com.css.biz.dto;

/**
 * 切片策略（T11-04）：一次切片使用的生效参数。
 * 由 {@link SliceStrategyVO} 的当前值或试算覆盖值归一化得到，服务内部使用。
 */
public record SliceStrategy(int chunkSize, int overlap, int sectionMax, int tableMax, boolean headingDetect) {
}
