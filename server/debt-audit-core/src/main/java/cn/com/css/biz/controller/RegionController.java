package cn.com.css.biz.controller;

import cn.com.css.biz.dto.RegionTreeVO;
import cn.com.css.biz.service.RegionService;
import cn.com.css.common.api.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/regions")
@RequiredArgsConstructor
public class RegionController {

    private final RegionService regionService;

    @GetMapping("/tree")
    public Result<List<RegionTreeVO>> tree() {
        return Result.ok(regionService.tree());
    }
}
