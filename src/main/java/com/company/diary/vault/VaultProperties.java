package com.company.diary.vault;

import com.company.diary.crypto.ArgonParams;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "diary.vault")
public record VaultProperties(Duration idleTimeout, int argonMemoryKib, int argonIterations, int argonParallelism) {

    public VaultProperties {
        if (idleTimeout == null) idleTimeout = Duration.ofMinutes(15);
        if (argonMemoryKib == 0) argonMemoryKib = 65536;
        if (argonIterations == 0) argonIterations = 3;
        if (argonParallelism == 0) argonParallelism = 1;
    }

    public ArgonParams argonParams() {
        return new ArgonParams(argonMemoryKib, argonIterations, argonParallelism);
    }
}
