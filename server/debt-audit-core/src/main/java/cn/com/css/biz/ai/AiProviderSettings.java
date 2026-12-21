package cn.com.css.biz.ai;

/**
 * 单个供应商的生效配置：数据库配置优先，缺失项由 yml 补足。
 */
public record AiProviderSettings(String code, String name, String baseUrl, String apiKey,
                                 String fastModel, String mainModel, String reviewModel,
                                 boolean enabled) {

    public boolean usable() {
        return enabled && baseUrl != null && !baseUrl.isBlank()
                && apiKey != null && !apiKey.isBlank();
    }

    public String modelOf(String modelKey) {
        return switch (modelKey == null ? "fast" : modelKey) {
            case "main" -> mainModel;
            case "review" -> reviewModel;
            default -> fastModel;
        };
    }

    public boolean hasModel() {
        return notBlank(fastModel) || notBlank(mainModel) || notBlank(reviewModel);
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
