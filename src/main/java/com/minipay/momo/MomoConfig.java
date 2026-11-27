package com.minipay.momo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Configuration
@EnableScheduling
@EnableConfigurationProperties(PayUnitProperties.class)
public class MomoConfig {

    private static final Logger log = LoggerFactory.getLogger(MomoConfig.class);

    /** The real PayUnit client when it's switched on and has credentials; otherwise one that refuses every call. */
    @Bean
    PayUnitGateway payUnitGateway(PayUnitProperties props) {
        if (props.configured()) {
            log.info("Mobile money: PayUnit ON ({} mode)", props.mode());
            return new HttpPayUnitGateway(props);
        }
        if (props.enabled()) {
            log.error("minipay.payunit.enabled=true but PAYUNIT_API_KEY / USER / PASSWORD are missing");
        }
        return new Unavailable();
    }

    static final class Unavailable implements PayUnitGateway {
        private static PayUnitException off() {
            return new PayUnitException("Mobile money is not connected.", false, null);
        }

        @Override public Reply collect(String r, BigDecimal a, String c, String g, String m) { throw off(); }
        @Override public Reply collectionStatus(String r) { throw off(); }
        @Override public Reply createPayout(String r, BigDecimal a, String c, String g, String n, String b) { throw off(); }
        @Override public Reply confirmPayout(String t, String n) { throw off(); }
        @Override public Reply payoutStatus(String t) { throw off(); }
    }

    /** Every minute: settle payments whose callback never arrived (or whose customer closed the app). */
    @Component
    static class Reconciler {
        private final MomoService momo;
        private final PayUnitProperties props;

        Reconciler(MomoService momo, PayUnitProperties props) {
            this.momo = momo;
            this.props = props;
        }

        @Scheduled(fixedDelayString = "${minipay.payunit.reconcile-ms:60000}", initialDelay = 30_000)
        void run() {
            if (!props.configured()) {
                return;
            }
            int settled = momo.reconcile();
            if (settled > 0) {
                log.info("Mobile money check: settled {} pending payment(s)", settled);
            }
        }
    }
}
