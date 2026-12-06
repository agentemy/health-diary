package com.example.healthdiary.monitoring;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
record WeeklyPlanScheduler(WeeklyPlanService plans) {
    @Scheduled(fixedDelay=30000)
    void remind() {
        plans.remind();
    }
}
