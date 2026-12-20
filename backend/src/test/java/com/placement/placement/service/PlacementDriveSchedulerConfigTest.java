package com.placement.placement.service;

import com.placement.offer.service.OfferExpiryScheduler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest(properties = {
        "app.drive.closure-scheduler-enabled=false",
        "app.offer.expiry-scheduler-enabled=true"
})
class PlacementDriveSchedulerConfigTest {

    @Autowired
    private ApplicationContext context;

    @Test
    void driveClosureScheduler_respectsPropertyIndependentlyOfOfferScheduler() {
        assertThat(context.getBeansOfType(PlacementDriveClosureScheduler.class)).isEmpty();
        assertThat(context.getBeansOfType(OfferExpiryScheduler.class)).hasSize(1);
    }
}
