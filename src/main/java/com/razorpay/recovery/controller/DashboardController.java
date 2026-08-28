package com.razorpay.recovery.controller;

import com.razorpay.recovery.repository.PaymentFailureEventRepository;
import com.razorpay.recovery.repository.OutcomeTrackingRepository;
import com.razorpay.recovery.service.MetricsService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DashboardController {

    private final PaymentFailureEventRepository eventRepository;
    private final OutcomeTrackingRepository outcomeRepository;
    private final MetricsService metricsService;

    public DashboardController(
            PaymentFailureEventRepository eventRepository,
            OutcomeTrackingRepository outcomeRepository,
            MetricsService metricsService) {
        this.eventRepository = eventRepository;
        this.outcomeRepository = outcomeRepository;
        this.metricsService = metricsService;
    }

    @GetMapping("/")
    public String dashboard(Model model) {
        model.addAttribute("totalEvents", eventRepository.count());
        model.addAttribute("recoveredCount", outcomeRepository.countByRetrySuccess(true));
        model.addAttribute("metrics", metricsService.calculateMetrics());
        return "dashboard";
    }
}
