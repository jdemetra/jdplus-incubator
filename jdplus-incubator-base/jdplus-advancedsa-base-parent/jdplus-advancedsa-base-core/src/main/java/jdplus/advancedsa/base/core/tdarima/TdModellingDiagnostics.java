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
package jdplus.advancedsa.base.core.tdarima;

import jdplus.sa.base.api.ComponentType;
import jdplus.sa.base.api.SeriesDecomposition;
import jdplus.sa.base.api.StationaryVarianceDecomposition;
import jdplus.sa.base.core.StationaryVarianceComputer;
import jdplus.sa.base.core.diagnostics.GenericSaTests;
import jdplus.toolkit.base.api.data.DoubleSeq;
import jdplus.toolkit.base.api.modelling.ComponentInformation;
import jdplus.toolkit.base.api.timeseries.TsData;
import jdplus.toolkit.base.api.timeseries.regression.ICalendarVariable;
import jdplus.toolkit.base.core.regsarima.regular.RegSarimaModel;

/**
 *
 * @author Jean Palate
 */
@lombok.Builder
@lombok.Value
public class TdModellingDiagnostics {

    private StationaryVarianceDecomposition varianceDecomposition;
    private GenericSaTests genericDiagnostics;
    private StationaryVarianceDecomposition tdVarianceDecomposition;
    private GenericSaTests tdGenericDiagnostics;

    public static TdModellingDiagnostics of(TdModellingResults results) {

        SeriesDecomposition finals = results.getFinals();
        if (finals == null) {
            return null;
        }

        boolean mul = finals.getMode().isMultiplicative();
        SeriesDecomposition cmps =
                results.getDecomposition().getArimaDecomposition().getComponents();
        SeriesDecomposition lcmps =
                results.getDecomposition().getArimaDecomposition().getStochasticSeries();
        TsData sa = cmps.getSeries(ComponentType.SeasonallyAdjusted, ComponentInformation.Value);
        TsData i = cmps.getSeries(ComponentType.Irregular, ComponentInformation.Value);
        TsData s = cmps.getSeries(ComponentType.Seasonal, ComponentInformation.Value);
        TsData si = mul ? TsData.multiply(s, i) : TsData.add(s, i);
        TsData y = cmps.getSeries(ComponentType.Series, ComponentInformation.Value);
        TsData lsa = lcmps.getSeries(ComponentType.SeasonallyAdjusted, ComponentInformation.Value);
        TsData li = lcmps.getSeries(ComponentType.Irregular, ComponentInformation.Value);
        TsData lin = lcmps.getSeries(ComponentType.Series, ComponentInformation.Value);

        GenericSaTests gsadiags = GenericSaTests.builder()
                .mul(mul)
                .regarima(results.getPreprocessing())
                .lin(lin)
                .res(results.getPreprocessing().fullResiduals())
                .y(y)
                .sa(sa)
                .irr(i)
                .si(si)
                .lsa(lsa)
                .lirr(li)
                .build();

        Builder builder = TdModellingDiagnostics.builder()
                .genericDiagnostics(gsadiags)
                .varianceDecomposition(varDecomposition(results.getPreprocessing(), cmps));
        TdDecompositionResults.TdArimaDecomposition tdArimaDecomposition =
                results.getDecomposition().getTdArimaDecomposition();
        if (tdArimaDecomposition != null) {

            SeriesDecomposition tdcmps = tdArimaDecomposition.getComponents();
            SeriesDecomposition tdlcmps = tdArimaDecomposition.getStochasticSeries();
            TsData tdsa = tdcmps.getSeries(ComponentType.SeasonallyAdjusted, ComponentInformation.Value);
            TsData tdi = tdcmps.getSeries(ComponentType.Irregular, ComponentInformation.Value);
            TsData tds = tdcmps.getSeries(ComponentType.Seasonal, ComponentInformation.Value);
            TsData tdsi = mul ? TsData.multiply(tds, tdi) : TsData.add(tds, tdi);
            TsData tdy = tdcmps.getSeries(ComponentType.Series, ComponentInformation.Value);
            TsData tdlsa = tdlcmps.getSeries(ComponentType.SeasonallyAdjusted, ComponentInformation.Value);
            TsData tdli = tdlcmps.getSeries(ComponentType.Irregular, ComponentInformation.Value);
            TsData tdlin = tdlcmps.getSeries(ComponentType.Series, ComponentInformation.Value);

            GenericSaTests tdgsadiags = GenericSaTests.builder()
                    .mul(mul)
                    .regarima(null)
                    .lin(lin)
                    .res(null)
                    .y(tdy)
                    .sa(tdsa)
                    .irr(tdi)
                    .si(tdsi)
                    .lsa(tdlsa)
                    .lirr(tdli)
                    .build();
            builder.tdGenericDiagnostics(tdgsadiags)
                    .tdVarianceDecomposition(varDecomposition(
                            results.getPreprocessing(),
                            results.getTdarima().finalResults().getCoefficients(),
                            tdcmps));
        }

        return builder.build();
    }

    private static StationaryVarianceDecomposition varDecomposition(
            RegSarimaModel preprocessing, SeriesDecomposition cmps) {
        StationaryVarianceComputer var = new StationaryVarianceComputer(StationaryVarianceComputer.HP);
        boolean mul = preprocessing.getDescription().isLogTransformation();
        TsData y = preprocessing.interpolatedSeries(false),
                t = cmps.getSeries(ComponentType.Trend, ComponentInformation.Value),
                seas = cmps.getSeries(ComponentType.Seasonal, ComponentInformation.Value),
                irr = cmps.getSeries(ComponentType.Irregular, ComponentInformation.Value),
                cal = preprocessing.getCalendarEffect(y.getDomain());

        TsData others;
        if (mul) {
            TsData all = TsData.multiply(t, seas, irr, cal);
            others = TsData.divide(y, all);
        } else {
            TsData all = TsData.add(t, seas, irr, cal);
            others = TsData.subtract(y, all);
        }
        return var.build(y, t, seas, irr, cal, others, mul);
    }

    private static StationaryVarianceDecomposition varDecomposition(
            RegSarimaModel preprocessing, DoubleSeq coefs, SeriesDecomposition cmps) {
        StationaryVarianceComputer var = new StationaryVarianceComputer(StationaryVarianceComputer.HP);
        boolean mul = preprocessing.getDescription().isLogTransformation();
        TsData y = preprocessing.interpolatedSeries(false),
                t = cmps.getSeries(ComponentType.Trend, ComponentInformation.Value),
                seas = cmps.getSeries(ComponentType.Seasonal, ComponentInformation.Value),
                irr = cmps.getSeries(ComponentType.Irregular, ComponentInformation.Value),
                cal =
                        TdModellingKernel.deterministicEffect(
                                preprocessing, coefs, null, v -> v.getCore() instanceof ICalendarVariable, true, true);

        TsData others;
        if (mul) {
            TsData all = TsData.multiply(t, seas, irr, cal);
            others = TsData.divide(y, all);
        } else {
            TsData all = TsData.add(t, seas, irr, cal);
            others = TsData.subtract(y, all);
        }
        return var.build(y, t, seas, irr, cal, others, mul);
    }
}
