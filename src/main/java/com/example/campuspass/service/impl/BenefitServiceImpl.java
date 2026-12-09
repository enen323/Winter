package com.example.campuspass.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.example.campuspass.entity.BenefitGrant;
import com.example.campuspass.mapper.BenefitGrantMapper;
import com.example.campuspass.service.IBenefitService;
import org.springframework.stereotype.Service;

@Service
public class BenefitServiceImpl extends ServiceImpl<BenefitGrantMapper, BenefitGrant>
        implements IBenefitService {

}
