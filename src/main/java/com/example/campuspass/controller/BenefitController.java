package com.example.campuspass.controller;

import com.example.campuspass.dto.Result;
import com.example.campuspass.service.IBenefitService;
import com.example.campuspass.vo.BenefitVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/benefit")
@Tag(name = "权益凭证")
public class BenefitController {

    @Autowired
    private IBenefitService benefitService;

    @Operation(description = "查询我名下所有有效入场凭证")
    @GetMapping("/mine")
    public Result<List<BenefitVO>> listMyBenefits() {
        return benefitService.listMyBenefits();
    }

    @Operation(description = "查询我在指定活动下的有效入场凭证")
    @GetMapping("/mine/activity/{activityId}")
    public Result<List<BenefitVO>> listMyBenefitsOfActivity(@PathVariable("activityId") Long activityId) {
        return benefitService.listMyBenefitsOfActivity(activityId);
    }
}
