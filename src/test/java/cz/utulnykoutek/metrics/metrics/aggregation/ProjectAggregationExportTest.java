package cz.utulnykoutek.metrics.metrics.aggregation;

import cz.utulnykoutek.metrics.metrics.definition.BuiltInMetricDefinition;
import cz.utulnykoutek.metrics.metrics.definition.MetricCatalog;
import cz.utulnykoutek.metrics.metrics.definition.MetricScope;
import cz.utulnykoutek.metrics.metrics.measurement.CoverageDimension;
import cz.utulnykoutek.metrics.metrics.measurement.CoverageEvidence;
import cz.utulnykoutek.metrics.metrics.measurement.MeasurementStore;
import cz.utulnykoutek.metrics.metrics.measurement.MetricMeasurement;
import cz.utulnykoutek.metrics.metrics.measurement.NumericResult;
import cz.utulnykoutek.metrics.metrics.measurement.ReasonCode;
import cz.utulnykoutek.metrics.metrics.measurement.SubjectRef;
import cz.utulnykoutek.metrics.metrics.measurement.UnavailableResult;
import cz.utulnykoutek.metrics.export.ProjectAggregationExporter;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectAggregationExportTest {
    private static final BuiltInMetricDefinition METRIC = BuiltInMetricDefinition.PHYSICAL_LOC;
    private static final String RUN = "java-metrics:test";

    @Test
    void deterministicJsonAndCsvIncludeAggregation() {
        MeasurementStore store = MeasurementStore.builder(MetricCatalog.builder().register(METRIC).build())
                .add(new MetricMeasurement(METRIC.id(), new SubjectRef(MetricScope.TYPE, "one"), RUN,
                        NumericResult.exact(BigDecimal.ONE)))
                .build();

        MetricAggregation aggregation = ProjectMetricAggregator.aggregate(store, METRIC.id(), MetricScope.TYPE, RUN);
        String json1 = ProjectAggregationExporter.toJson(List.of(aggregation));
        String json2 = ProjectAggregationExporter.toJson(List.of(aggregation));
        String csv = ProjectAggregationExporter.toCsv(List.of(aggregation));

        assertTrue(json1.equals(json2));
        assertTrue(json1.contains("\"metricId\":\"java.physical-loc\""));
        assertTrue(csv.contains("primary,sum,1"));
        assertTrue(csv.contains(",counts,n-total,1"));
        assertTrue(csv.contains(",counts,n-ok,1"));
        assertTrue(csv.contains(",sensitivity,n-observed-fragments,0"));
    }

    @Test
    void csvCarriesCompletenessCountsSensitivityReasonsAndCoverage() {
        MeasurementStore store = MeasurementStore.builder(MetricCatalog.builder().register(METRIC).build())
                .add(new MetricMeasurement(METRIC.id(), new SubjectRef(MetricScope.TYPE, "exact"), RUN,
                        NumericResult.exact(BigDecimal.ONE)))
                .add(new MetricMeasurement(METRIC.id(), new SubjectRef(MetricScope.TYPE, "partial"), RUN,
                        NumericResult.atLeast(BigDecimal.valueOf(5),
                                Set.of(ReasonCode.UNRESOLVED_TYPE),
                                List.of(new CoverageEvidence(CoverageDimension.TYPE_REFERENCES, 3, 5)))))
                .add(new MetricMeasurement(METRIC.id(), new SubjectRef(MetricScope.TYPE, "unavailable"), RUN,
                        new UnavailableResult(Set.of(ReasonCode.PROVIDER_FAILED))))
                .build();

        MetricAggregation aggregation = ProjectMetricAggregator.aggregate(store, METRIC.id(), MetricScope.TYPE, RUN);
        String json = ProjectAggregationExporter.toJson(List.of(aggregation));
        String csv = ProjectAggregationExporter.toCsv(List.of(aggregation));

        assertTrue(json.contains("\"nTotal\":3"));
        assertTrue(json.contains("\"nPartial\":1"));
        assertTrue(json.contains("\"nUnavailable\":1"));
        assertTrue(csv.contains(",counts,n-total,3"), csv);
        assertTrue(csv.contains(",counts,n-partial,1"), csv);
        assertTrue(csv.contains(",counts,n-unavailable,1"), csv);
        assertTrue(csv.contains(",sensitivity,n-observed-fragments,0"), csv);
        assertTrue(csv.contains(",sensitivity-reason,reason,UNRESOLVED_TYPE"), csv);
        assertTrue(csv.contains(",sensitivity-reason,reason,PROVIDER_FAILED"), csv);
        assertTrue(csv.contains(",sensitivity-coverage,TYPE_REFERENCES,3/5"), csv);
        assertTrue(csv.contains(",sensitivity-lower,minimum,1"), csv);
        assertTrue(json.indexOf("PROVIDER_FAILED") < json.indexOf("UNRESOLVED_TYPE"),
                "JSON sensitivity reasons must be sorted for byte-for-byte determinism: " + json);
    }

    @Test
    void csvMarksMissingPrimaryAndSensitivityResultsExplicitly() {
        MeasurementStore store = MeasurementStore.builder(MetricCatalog.builder().register(METRIC).build())
                .add(new MetricMeasurement(METRIC.id(), new SubjectRef(MetricScope.TYPE, "unavailable"), RUN,
                        new UnavailableResult(Set.of(ReasonCode.PROVIDER_FAILED))))
                .build();

        MetricAggregation aggregation = ProjectMetricAggregator.aggregate(store, METRIC.id(), MetricScope.TYPE, RUN);
        String csv = ProjectAggregationExporter.toCsv(List.of(aggregation));

        assertTrue(csv.contains(",primary,result-kind,none"), csv);
        assertTrue(csv.contains(",sensitivity-lower,result-kind,none"), csv);
        assertTrue(csv.contains(",sensitivity-upper,result-kind,none"), csv);
        assertTrue(csv.contains(",counts,n-unavailable,1"), csv);
    }
}