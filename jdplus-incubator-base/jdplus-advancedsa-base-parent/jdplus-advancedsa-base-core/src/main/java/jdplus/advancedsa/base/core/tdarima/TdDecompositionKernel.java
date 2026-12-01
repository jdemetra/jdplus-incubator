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

import java.util.Arrays;
import java.util.function.IntFunction;
import jdplus.advancedsa.base.core.ssf.Utility;
import jdplus.sa.base.api.ComponentType;
import jdplus.sa.base.api.DecompositionMode;
import jdplus.sa.base.api.SeriesDecomposition;
import jdplus.toolkit.base.api.modelling.ComponentInformation;
import jdplus.toolkit.base.api.processing.ProcessingLog;
import jdplus.toolkit.base.api.timeseries.TsData;
import jdplus.toolkit.base.api.timeseries.TsPeriod;
import jdplus.toolkit.base.core.arima.IArimaModel;
import jdplus.toolkit.base.core.dstats.LogNormal;
import jdplus.toolkit.base.core.math.matrices.FastMatrix;
import jdplus.toolkit.base.core.sarima.SarimaModel;
import jdplus.toolkit.base.core.ssf.akf.AkfToolkit;
import jdplus.toolkit.base.core.ssf.akf.QAugmentation;
import jdplus.toolkit.base.core.ssf.arima.SsfUcarima;
import jdplus.toolkit.base.core.ssf.composite.CompositeSsf;
import jdplus.toolkit.base.core.ssf.univariate.DefaultSmoothingResults;
import jdplus.toolkit.base.core.ssf.univariate.SsfData;
import jdplus.toolkit.base.core.ucarima.UcarimaModel;

/**
 *
 * @author Jean Palate
 */
@lombok.experimental.UtilityClass
public class TdDecompositionKernel {

    public TdDecompositionResults.ArimaDecomposition process(
            TsData ls, SarimaModel arima, boolean mul, boolean bias, ProcessingLog log) {
        TdDecompositionResults.ArimaDecomposition.Builder builder = TdDecompositionResults.ArimaDecomposition.builder();
        UcarimaModel ucm = TdArimaDecomposer.ucm(arima, ls.getAnnualFrequency());
        builder.ucm(ucm);
        CompositeSsf ssf = SsfUcarima.of(ucm);

        DefaultSmoothingResults srslts =
                AkfToolkit.smooth(ssf, new SsfData(ls.getValues()), true, true, true, QAugmentation.QType.NORMAL);
        int[] cmps = ssf.componentsPosition();
        TsPeriod start = ls.getStart();
        TsData trend = TsData.of(start, srslts.getComponent(cmps[0]));
        TsData seas = TsData.of(start, srslts.getComponent(cmps[1]));
        TsData irr = TsData.of(start, srslts.getComponent(cmps[2]));
        TsData etrend = TsData.of(start, srslts.getComponentVariance(cmps[0])).fn(x -> x < 0 ? 0 : Math.sqrt(x));
        TsData eseas = TsData.of(start, srslts.getComponentVariance(cmps[1])).fn(x -> x < 0 ? 0 : Math.sqrt(x));
        TsData eirr = TsData.of(start, srslts.getComponentVariance(cmps[2])).fn(x -> x < 0 ? 0 : Math.sqrt(x));
        TsData sa = TsData.subtract(ls, seas);
        SeriesDecomposition decomp = SeriesDecomposition.builder(DecompositionMode.Additive)
                .add(ls, ComponentType.Series)
                .add(trend, ComponentType.Trend)
                .add(seas, ComponentType.Seasonal)
                .add(irr, ComponentType.Irregular)
                .add(sa, ComponentType.SeasonallyAdjusted)
                .add(etrend, ComponentType.Trend, ComponentInformation.Stdev)
                .add(eseas, ComponentType.Seasonal, ComponentInformation.Stdev)
                .add(eirr, ComponentType.Irregular, ComponentInformation.Stdev)
                .add(eseas, ComponentType.SeasonallyAdjusted, ComponentInformation.Stdev)
                .build();
        builder.stochasticSeries(decomp);
        if (mul) {
            decomp = correctBias(ls.exp(), decomp, bias);
        }
        builder.components(decomp);
        return builder.build();
    }

    public TdDecompositionResults.TdArimaDecomposition process(
            TsData ls, TdSarimaResults rslts, boolean mul, boolean bias, ProcessingLog log) {
        try {
            TdDecompositionResults.TdArimaDecomposition.Builder builder =
                    TdDecompositionResults.TdArimaDecomposition.builder();
            int n = ls.length();
            IntFunction<IArimaModel> fmodels = rslts.getModel().models();
            TdArimaDecomposer ucmKernel = new TdArimaDecomposer(ls.getAnnualFrequency(), n, fmodels, log);
            UcarimaModel[] ucarimaModels = ucmKernel.ucarimaModels();
            builder.ucms(Arrays.asList(ucarimaModels));
            CompositeSsf ssf = TdSsfUcarima.of(n, i -> ucarimaModels[i]);
            int[] dim = ssf.componentsDimension();
            FastMatrix cmps = FastMatrix.make(n, dim.length);
            FastMatrix ecmps = FastMatrix.make(n, dim.length);
            Utility.smoothedComponents(ssf, ls.getValues(), cmps, ecmps);
            ecmps.apply(x -> x > 0 ? Math.sqrt(x) : 0);
            TsPeriod start = ls.getStart();
            TsData trend = TsData.of(start, cmps.column(0));
            TsData seas = TsData.of(start, cmps.column(1));
            TsData irr = TsData.of(start, cmps.column(2));
            TsData etrend = TsData.of(start, ecmps.column(0));
            TsData eseas = TsData.of(start, ecmps.column(1));
            TsData eirr = TsData.of(start, ecmps.column(2));
            TsData sa = TsData.subtract(ls, seas);
            SeriesDecomposition decomp = SeriesDecomposition.builder(DecompositionMode.Additive)
                    .add(ls, ComponentType.Series)
                    .add(trend, ComponentType.Trend)
                    .add(seas, ComponentType.Seasonal)
                    .add(irr, ComponentType.Irregular)
                    .add(sa, ComponentType.SeasonallyAdjusted)
                    .add(etrend, ComponentType.Trend, ComponentInformation.Stdev)
                    .add(eseas, ComponentType.Seasonal, ComponentInformation.Stdev)
                    .add(eirr, ComponentType.Irregular, ComponentInformation.Stdev)
                    .add(eseas, ComponentType.SeasonallyAdjusted, ComponentInformation.Stdev)
                    .build();
            builder.stochasticSeries(decomp);
            if (mul) {
                decomp = correctBias(ls.exp(), decomp, bias);
            }
            builder.components(decomp);
            return builder.build();
        } catch (Exception err) {
            return null;
        }
    }

    public SeriesDecomposition correctBias(TsData y, SeriesDecomposition ldecomp, boolean bias) {
        int period = y.getAnnualFrequency();
        SeriesDecomposition.Builder decomp =
                SeriesDecomposition.builder(DecompositionMode.Multiplicative).add(y, ComponentType.Series);

        int n = y.length();
        int ny = n - n % period;

        double ibias = 1, sbias = 1;
        TsData s = ldecomp.getSeries(ComponentType.Seasonal, ComponentInformation.Value);
        if (s != null) {
            s = s.exp();
            if (bias) {
                sbias = s.getValues().range(0, ny).average();
                s = s.multiply(1 / sbias);
            }
            decomp.add(s, ComponentType.Seasonal);
            TsData se = ldecomp.getSeries(ComponentType.Seasonal, ComponentInformation.Stdev);
            if (se != null) {
                decomp.add(correctStdevForLog(se, s), ComponentType.Seasonal, ComponentInformation.Stdev);
            }
        }
        TsData i = ldecomp.getSeries(ComponentType.Irregular, ComponentInformation.Value);
        if (i != null) {
            i = i.exp();
            if (bias) {
                ibias = i.getValues().average();
                i = i.multiply(1 / ibias);
            }
            decomp.add(i, ComponentType.Irregular);
            TsData ie = ldecomp.getSeries(ComponentType.Irregular, ComponentInformation.Stdev);
            if (ie != null) {
                decomp.add(correctStdevForLog(ie, i), ComponentType.Irregular, ComponentInformation.Stdev);
            }
        }
        // correct T = Y /(S * I) (-> *sbias*ibias)
        TsData t = ldecomp.getSeries(ComponentType.Trend, ComponentInformation.Value);
        if (t != null) {
            t = t.exp();
            if (bias) {
                double tbias = sbias * ibias;
                t = t.multiply(tbias);
            }
            decomp.add(t, ComponentType.Trend);
            TsData te = ldecomp.getSeries(ComponentType.Trend, ComponentInformation.Stdev);
            if (te != null) {
                decomp.add(correctStdevForLog(te, t), ComponentType.Trend, ComponentInformation.Stdev);
            }
        }
        TsData sa = TsData.divide(y, s);
        decomp.add(sa, ComponentType.SeasonallyAdjusted);
        TsData sae = ldecomp.getSeries(ComponentType.SeasonallyAdjusted, ComponentInformation.Stdev);
        if (sae != null) {
            decomp.add(correctStdevForLog(sae, sa), ComponentType.SeasonallyAdjusted, ComponentInformation.Stdev);
        }

        i = TsData.divide(sa, t);
        decomp.add(i, ComponentType.Irregular);

        decomp.add(y, ComponentType.Series);
        return decomp.build();
    }

    private TsData correctStdevForLog(TsData e, TsData s) {
        return e.fastFn(s, (stde, m) -> LogNormal.stdev2(m, stde));
    }
}
