package com.example.campuspass.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.example.campuspass.entity.EventFailed;
import com.example.campuspass.mapper.EventFailedMapper;
import com.example.campuspass.service.IEventFailedService;
import org.springframework.stereotype.Service;

@Service
public class EventFailedServiceImpl extends ServiceImpl<EventFailedMapper, EventFailed>
        implements IEventFailedService {

}
