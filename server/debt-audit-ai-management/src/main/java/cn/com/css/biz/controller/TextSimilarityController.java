package cn.com.css.biz.controller;

import cn.com.css.biz.dto.TextSimilarityRequest;
import cn.com.css.biz.dto.TextSimilarityVO;
import cn.com.css.biz.service.TextSimilarityService;
import cn.com.css.common.api.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai/similarity")
@RequiredArgsConstructor
public class TextSimilarityController {

    private final TextSimilarityService similarityService;

    @PostMapping("/compare")
    @PreAuthorize("hasAuthority('ai:similarity:compare')")
    public Result<TextSimilarityVO> compare(@RequestBody TextSimilarityRequest request) {
        return Result.ok(similarityService.compare(request));
    }
}
