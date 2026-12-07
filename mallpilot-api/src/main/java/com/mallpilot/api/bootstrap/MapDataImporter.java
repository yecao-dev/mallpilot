package com.mallpilot.api.bootstrap;

import com.mallpilot.common.entity.MapEdgeEntity;
import com.mallpilot.common.entity.MapNodeEntity;
import com.mallpilot.common.entity.StoreEntity;
import com.mallpilot.common.mapper.MapEdgeMapper;
import com.mallpilot.common.mapper.MapNodeMapper;
import com.mallpilot.common.mapper.StoreMapper;
import com.mallpilot.core.io.MallCsvLoader;
import com.mallpilot.core.model.MallData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;

/**
 * On startup, replaces the map tables with the contents of data/&lt;mall&gt;/*.csv.
 *
 * <p>The CSV files are the source of truth for map data (they live in git and are edited by hand after
 * walking the mall), so a full replace inside one transaction is simpler than diffing, and a bad CSV
 * leaves the old data untouched because the transaction rolls back.
 */
@Component
public class MapDataImporter implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(MapDataImporter.class);

    private final MapNodeMapper nodeMapper;
    private final MapEdgeMapper edgeMapper;
    private final StoreMapper storeMapper;
    private final Path dataDir;

    public MapDataImporter(MapNodeMapper nodeMapper, MapEdgeMapper edgeMapper, StoreMapper storeMapper,
                           @Value("${mallpilot.data-dir}") String dataDir) {
        this.nodeMapper = nodeMapper;
        this.edgeMapper = edgeMapper;
        this.storeMapper = storeMapper;
        this.dataDir = Path.of(dataDir);
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        // Parse and validate first, so a broken CSV fails before we touch the database.
        MallData data = MallCsvLoader.load(dataDir);

        storeMapper.deleteAll();
        edgeMapper.deleteAll();
        nodeMapper.deleteAll();

        data.nodes().forEach(n -> nodeMapper.insert(
                new MapNodeEntity(n.id(), n.floor(), n.x(), n.y(), n.type().name())));
        data.edges().forEach(e -> edgeMapper.insert(
                new MapEdgeEntity(e.from(), e.to(), e.walkSeconds(), e.bidirectional())));
        data.stores().forEach(s -> storeMapper.insert(
                new StoreEntity(s.id(), s.name(), s.category(), s.floor(), s.nodeId(),
                        s.openTime(), s.closeTime(), s.defaultDwellMin())));

        log.info("Imported map data from {}: {} nodes, {} edges, {} stores",
                dataDir.toAbsolutePath().normalize(), data.nodes().size(), data.edges().size(), data.stores().size());
    }
}
