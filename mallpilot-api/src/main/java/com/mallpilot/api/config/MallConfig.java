package com.mallpilot.api.config;

import com.mallpilot.core.graph.DistanceTable;
import com.mallpilot.core.graph.MallGraph;
import com.mallpilot.core.io.MallCsvLoader;
import com.mallpilot.core.model.MallData;
import com.mallpilot.core.solver.RouteSolver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;

/**
 * Builds the in-memory mall model once at startup and hands it to Spring as beans.
 *
 * <p>The map is tiny and never changes while the app runs, so every request reads these shared,
 * immutable objects instead of querying MySQL. The database copy (see MapDataImporter) is for SQL
 * joins later, e.g. reports joined with store names.
 */
@Configuration
public class MallConfig {

    @Bean
    public MallData mallData(@Value("${mallpilot.data-dir}") String dataDir) {
        return MallCsvLoader.load(Path.of(dataDir));
    }

    @Bean
    public MallGraph mallGraph(MallData data) {
        return new MallGraph(data);
    }

    @Bean
    public DistanceTable distanceTable(MallGraph graph, MallData data) {
        return new DistanceTable(graph, data.nodes());
    }

    @Bean
    public RouteSolver routeSolver(MallData data, DistanceTable distances) {
        return new RouteSolver(data, distances);
    }
}
