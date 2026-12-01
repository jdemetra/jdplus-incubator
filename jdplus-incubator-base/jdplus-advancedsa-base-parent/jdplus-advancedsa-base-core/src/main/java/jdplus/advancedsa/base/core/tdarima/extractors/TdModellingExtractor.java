/*
 * Copyright 2026 JDemetra+.
 * Licensed under the EUPL, Version 1.2 or – as soon they will be approved
 * by the European Commission - subsequent versions of the EUPL (the "Licence");
 * You may not use this work except in compliance with the Licence.
 * You may obtain a copy of the Licence at:
 *
 *      https://joinup.ec.europa.eu/software/page/eupl
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the Licence is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the Licence for the specific language governing permissions and
 * limitations under the Licence.
 */
package jdplus.advancedsa.base.core.tdarima.extractors;

import jdplus.advancedsa.base.core.tdarima.TdDecompositionResults;
import jdplus.advancedsa.base.core.tdarima.TdModellingResults;
import jdplus.sa.base.api.ComponentType;
import jdplus.sa.base.api.SaDictionaries;
import jdplus.sa.base.api.SeriesDecomposition;
import jdplus.toolkit.base.api.information.InformationExtractor;
import jdplus.toolkit.base.api.information.InformationMapping;
import jdplus.toolkit.base.api.modelling.ComponentInformation;
import jdplus.toolkit.base.api.timeseries.TsData;
import nbbrd.design.Development;
import nbbrd.service.ServiceProvider;

/**
 *
 * @author Jean Palate
 */
@Development(status = Development.Status.Release)
@ServiceProvider(InformationExtractor.class)
public class TdModellingExtractor extends InformationMapping<TdModellingResults> {

    private TsData finalSeries(TdModellingResults source, ComponentType type, ComponentInformation info) {
        SeriesDecomposition finals = source.getFinals();
        if (finals == null) {
            return null;
        } else {
            return finals.getSeries(type, info);
        }
    }

    public TdModellingExtractor() {
        delegate(SaDictionaries.DECOMPOSITION, TdDecompositionResults.class, source -> source.getDecomposition());

        set(
                SaDictionaries.Y,
                TsData.class,
                source -> finalSeries(source, ComponentType.Series, ComponentInformation.Value));
        set(
                SaDictionaries.SA,
                TsData.class,
                source -> finalSeries(source, ComponentType.SeasonallyAdjusted, ComponentInformation.Value));
        set(
                SaDictionaries.T,
                TsData.class,
                source -> finalSeries(source, ComponentType.Trend, ComponentInformation.Value));
        set(
                SaDictionaries.S,
                TsData.class,
                source -> finalSeries(source, ComponentType.Seasonal, ComponentInformation.Value));
        set(
                SaDictionaries.I,
                TsData.class,
                source -> finalSeries(source, ComponentType.Irregular, ComponentInformation.Value));
    }

    @Override
    public Class<TdModellingResults> getSourceClass() {
        return TdModellingResults.class;
    }
}
