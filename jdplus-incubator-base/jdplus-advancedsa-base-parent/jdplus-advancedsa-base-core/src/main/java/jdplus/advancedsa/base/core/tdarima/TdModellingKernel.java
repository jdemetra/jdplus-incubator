/*
 * Copyright 2025 JDemetra+.
 * Licensed under the EUPL, Version 1.2 or – as soon they will be approved
 * by the European Commission - subsequent versions preliminarySpecOf the EUPL (the "Licence");
 * You may not use this work except in compliance with the Licence.
 * You may obtain a copy preliminarySpecOf the Licence at:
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

import java.util.function.Predicate;
import jdplus.advancedsa.base.api.tdarima.Orders;
import jdplus.advancedsa.base.api.tdarima.TdEstimationSpec;
import jdplus.advancedsa.base.api.tdarima.TdModelSpec;
import jdplus.advancedsa.base.core.regarima.FastKernel;
import jdplus.sa.base.api.ComponentType;
import jdplus.sa.base.api.DecompositionMode;
import jdplus.sa.base.api.SaVariable;
import jdplus.sa.base.api.SeriesDecomposition;
import jdplus.sa.base.core.PreliminaryChecks;
import jdplus.toolkit.base.api.data.DoubleSeq;
import jdplus.toolkit.base.api.data.DoubleSeqCursor;
import jdplus.toolkit.base.api.data.Parameter;
import jdplus.toolkit.base.api.modelling.ComponentInformation;
import jdplus.toolkit.base.api.modelling.regular.SeriesSpec;
import jdplus.toolkit.base.api.processing.ProcessingLog;
import jdplus.toolkit.base.api.timeseries.TsData;
import jdplus.toolkit.base.api.timeseries.TsDomain;
import jdplus.toolkit.base.api.timeseries.regression.ModellingContext;
import jdplus.toolkit.base.api.timeseries.regression.Variable;
import jdplus.toolkit.base.core.data.DataBlock;
import jdplus.toolkit.base.core.data.DataBlockIterator;
import jdplus.toolkit.base.core.math.matrices.FastMatrix;
import jdplus.toolkit.base.core.modelling.GeneralLinearModel;
import jdplus.toolkit.base.core.modelling.regression.Regression;
import jdplus.toolkit.base.core.regsarima.regular.RegSarimaModel;
import jdplus.toolkit.base.core.sarima.SarimaModel;

/**
 * @author Jean Palate
 */
public class TdModellingKernel {

    private static PreliminaryChecks.Tool preliminarySpecOf(TdModelSpec spec) {

        SeriesSpec series = spec.getPreprocessing().getSeries();
        return (s, logs) -> {
            TsData sc = s.select(series.getSpan());
            if (series.isPreliminaryCheck()) {
                PreliminaryChecks.testSeries(sc);
            }
            if (!spec.getPreprocessing().isEnabled()) {
                return s.select(series.getSpan());
            } else {
                return s;
            }
        };
    }

    public TdModellingKernel() {}

    //    private DoubleSeq curP, curDelta;
    //    private FastMatrix curPCov, curDeltaCov;
    //
    /**
     * Raw estimation
     *
     * @param s variable
     * @param spec
     * @param context
     * @param log
     * @return
     */
    public TdModellingResults process(TsData s, TdModelSpec spec, ModellingContext context, ProcessingLog log) {
        if (log == null) {
            log = ProcessingLog.dummy();
        }
        try {
            spec = spec.setFrequency(s.getAnnualFrequency());
            // Step 0. Preliminary checks
            TsData sc = preliminarySpecOf(spec).check(s, log);
            TsData original = sc;
            // Step 1. Preprocessing
            RegSarimaModel preprocessing = null;
            FastMatrix X = null;
            DoubleSeq y = sc.getValues();
            int period = sc.getAnnualFrequency();
            //            X12plusPreadjustment preadjustment;
            // TODO : backcasts/forecasts
            Orders orders = Orders.airline();
            FastKernel preprocessor = FastKernel.of(spec.getPreprocessing(), context);
            if (preprocessor != null) {
                // we have to remove fixed effects preliminarySpecOf the transformed series
                preprocessing = preprocessor.process(sc, log);
                original = preprocessing.getDescription().getSeries();
                sc = preprocessing.interpolatedSeries(true);
                TsDomain domain = sc.getDomain();
                TsData preadj = preprocessing.preadjustmentEffect(domain, v -> true);
                sc = TsData.subtract(sc, preadj);
                X = preprocessing.regressionMatrix(domain);
                y = sc.getValues();

                orders = Orders.of(preprocessing.specification());
            }
            TdEstimationSpec tdspec = spec.getTdarima();
            TdEstimationSpec.Builder tdbuilder = tdspec.toBuilder();

            if (spec.isUsingPreprocessing()) {
                tdbuilder.tdspec(tdspec.getTdspec().toBuilder().orders(orders).build());
            } else {
                tdbuilder.tdspec(tdspec.getTdspec().toBuilder()
                        .orders(spec.getTdarima().getTdspec().getOrders())
                        .build());
            }
            int n = sc.length(), p0 = 0, p1 = n - 1, v0 = 0, v1 = n - 1;
            if (spec.getStartArimaRamp() != null) {
                p0 = sc.getDomain().indexOf(spec.getStartArimaRamp().atStartOfDay());
                p0 = Math.max(Math.min(p0, p1), 0);
            }
            if (spec.getStartVarianceRamp() != null) {
                v0 = sc.getDomain().indexOf(spec.getStartVarianceRamp().atStartOfDay());
                v0 = Math.max(Math.min(v0, v1), 0);
            }
            if (spec.getEndArimaRamp() != null) {
                p1 = sc.getDomain().indexOf(spec.getEndArimaRamp().atStartOfDay());
                p1 = Math.min(Math.max(p0, p1), n - 1);
            }
            if (spec.getEndVarianceRamp() != null) {
                v1 = sc.getDomain().indexOf(spec.getEndVarianceRamp().atStartOfDay());
                v1 = Math.min(Math.max(v0, v1), n - 1);
            }
            tdspec = tdbuilder
                    .startArimaRamp(p0)
                    .endArimaRamp(p1)
                    .startVarianceRamp(v0)
                    .endVarianceRamp(v1)
                    .build();

            TdKernel tdkernel = TdKernel.of(tdspec);
            TdResults tdrslts = tdkernel.process(y, period, false, X, log);

            boolean mul = false;
            TsData series = original;
            TsData ls = original;
            DoubleSeq coefs = DoubleSeq.empty();
            if (preprocessing != null) {
                mul = preprocessing.getDescription().isLogTransformation();
                series = preprocessing.interpolatedSeries(false);
                TsData det = preprocessing.deterministicEffect(
                        null, v -> !SaVariable.isRegressionEffect(v, ComponentType.Undefined));
                det = preprocessing.backTransform(det, true);
                if (mul) {
                    ls = TsData.divide(series, det).log();
                } else {
                    ls = TsData.subtract(series, det);
                }
                coefs = preprocessing.getEstimation().getCoefficients();
            }
            TdDecompositionResults.ArimaDecomposition arimaDecomposition = null;
            TdDecompositionResults.TdArimaDecomposition tdArimaDecomposition = null;
            if (spec.isUsingPreprocessing() && preprocessing != null) {
                arimaDecomposition =
                        TdDecompositionKernel.process(ls, preprocessing.arima(), mul, spec.isBiasCorrection(), log);
            } else if (tdrslts != null) {
                SarimaModel arima = tdrslts.getStart().getModel().arima();
                arimaDecomposition = TdDecompositionKernel.process(ls, arima, mul, spec.isBiasCorrection(), log);
            }
            SeriesDecomposition finals = null;
            if (arimaDecomposition != null) {
                finals = arimaDecomposition.getComponents();
            }
            if (tdrslts != null && tdrslts.isTimeVarying()) {
                TdSarimaResults r = tdrslts.finalResults();
                TsData tdls = original;
                if (preprocessing != null) {
                    TsData det = deterministicEffect(
                            preprocessing,
                            r.getCoefficients(),
                            null,
                            v -> !SaVariable.isRegressionEffect(v, ComponentType.Undefined));
                    coefs = r.getCoefficients();
                    det = preprocessing.backTransform(det, true);
                    if (mul) {
                        tdls = TsData.divide(series, det).log();
                    } else {
                        series = TsData.subtract(series, det);
                        tdls = series;
                    }
                }
                tdArimaDecomposition = TdDecompositionKernel.process(tdls, r, mul, spec.isBiasCorrection(), log);
                if (tdArimaDecomposition != null) {
                    finals = tdArimaDecomposition.getComponents();
                }
            }

            if (preprocessing != null) {
                finals = merge(preprocessing, coefs, finals);
            }

            return TdModellingResults.builder()
                    .originalSeries(original)
                    .preprocessing(preprocessing)
                    .tdarima(tdrslts)
                    .log(log)
                    .decomposition(new TdDecompositionResults(arimaDecomposition, tdArimaDecomposition))
                    .finals(finals)
                    .build();

        } catch (Exception err) {
            log.error(err);
            return null;
        }
    }

    public static TsData deterministicEffect(
            GeneralLinearModel model,
            DoubleSeq coeff,
            TsDomain domain,
            Predicate<Variable> test,
            boolean backTransform,
            boolean lp) {
        TsData det = deterministicEffect(model, coeff, domain, test);
        if (det == null || !backTransform) {
            return det;
        }
        return model.backTransform(det, lp);
    }

    public static TsData deterministicEffect(
            GeneralLinearModel model, DoubleSeq coeff, TsDomain domain, Predicate<Variable> test) {
        GeneralLinearModel.Description description = model.getDescription();
        if (domain == null) {
            domain = description.getSeries().getDomain();
        } else if (domain.isEmpty()) return null;
        DataBlock all = DataBlock.make(domain.getLength());
        Variable[] variables = description.getVariables();
        if (variables.length > 0) {
            DoubleSeqCursor cursor = coeff.cursor();
            for (int i = 0; i < variables.length; ++i) {
                Variable cur = variables[i];
                if (test.test(cur)) {
                    FastMatrix m = Regression.matrix(domain, cur.getCore());
                    int ic = 0;
                    DataBlockIterator cols = m.columnsIterator();
                    while (cols.hasNext()) {
                        DataBlock col = cols.next();
                        Parameter c = cur.getCoefficient(ic++);
                        if (c.isFree()) {
                            all.addAY(cursor.getAndNext(), col);
                        } else {
                            all.addAY(c.getValue(), col);
                        }
                    }
                } else {
                    cursor.skip(cur.freeCoefficientsCount());
                }
            }
        }
        return TsData.ofInternal(domain.getStartPeriod(), all.getStorage());
    }

    public <M> SeriesDecomposition merge(GeneralLinearModel<M> model, DoubleSeq coefs, SeriesDecomposition sadecomp) {
        boolean mul = model.getDescription().isLogTransformation();
        SeriesDecomposition.Builder builder =
                SeriesDecomposition.builder(mul ? DecompositionMode.Multiplicative : DecompositionMode.Additive);

        TsData orig = model.getDescription().getSeries();
        TsDomain domain = orig.getDomain();

        TsData f = sadecomp.getSeries(ComponentType.Series, ComponentInformation.Forecast);
        TsData b = sadecomp.getSeries(ComponentType.Series, ComponentInformation.Backcast);

        int nf = f == null ? 0 : f.length();
        int nb = b == null ? 0 : b.length();
        int n0 = 0, n1 = nb, n2 = nb + domain.getLength(), n3 = n2 + nf;

        TsDomain cdomain = domain.extend(nb, nf);
        //        TsPeriod start = domain.getStartPeriod(), bstart = cdomain.getStartPeriod(), fstart =
        // domain.getEndPeriod();

        TsData detT = deterministicEffect(model, coefs, cdomain, ComponentType.Trend, false);
        TsData detS = deterministicEffect(model, coefs, cdomain, ComponentType.Seasonal, false);
        TsData detC = deterministicEffect(model, coefs, cdomain, ComponentType.CalendarEffect, false);
        detS = op(mul, detS, detC);
        TsData detI = deterministicEffect(model, coefs, cdomain, ComponentType.Irregular, false);
        TsData detY = deterministicEffect(model, coefs, cdomain, ComponentType.Series, false);
        TsData detSA = deterministicEffect(model, coefs, cdomain, ComponentType.SeasonallyAdjusted, false);

        TsData y = inv_op(mul, orig, detY.range(n1, n2));
        builder.add(y, ComponentType.Series);

        // core
        TsData t = op(mul, detT.range(n1, n2), sadecomp.getSeries(ComponentType.Trend, ComponentInformation.Value));
        if (t != null) {
            builder.add(t, ComponentType.Trend);
        }
        TsData s = op(mul, detS.range(n1, n2), sadecomp.getSeries(ComponentType.Seasonal, ComponentInformation.Value));
        if (s != null) {
            builder.add(s, ComponentType.Seasonal);
        }
        TsData i = op(mul, detI.range(n1, n2), sadecomp.getSeries(ComponentType.Irregular, ComponentInformation.Value));
        if (i != null) {
            builder.add(i, ComponentType.Irregular);
        }
        TsData sa = op(
                mul,
                detSA.range(n1, n2),
                detT.range(n1, n2),
                detI.range(n1, n2),
                sadecomp.getSeries(ComponentType.SeasonallyAdjusted, ComponentInformation.Value));
        if (sa != null) {
            builder.add(sa, ComponentType.SeasonallyAdjusted);
        }

        // backcast
        if (nb > 0) {
            TsData all = op(mul, detT.range(n0, n1), detS.range(n0, n1), detI.range(n0, n1), b);
            builder.add(all, ComponentType.Series, ComponentInformation.Backcast);
            TsData bt =
                    op(mul, detT.range(n0, n1), sadecomp.getSeries(ComponentType.Trend, ComponentInformation.Backcast));
            if (bt != null) {
                builder.add(bt, ComponentType.Trend, ComponentInformation.Backcast);
            }
            TsData bs = op(
                    mul, detS.range(n0, n1), sadecomp.getSeries(ComponentType.Seasonal, ComponentInformation.Backcast));
            if (bs != null) {
                builder.add(bs, ComponentType.Seasonal, ComponentInformation.Backcast);
            }
            TsData bi = op(
                    mul,
                    detI.range(n0, n1),
                    sadecomp.getSeries(ComponentType.Irregular, ComponentInformation.Backcast));
            if (bi != null) {
                builder.add(bi, ComponentType.Irregular, ComponentInformation.Backcast);
            }
            TsData bsa = op(
                    mul,
                    detSA.range(n0, n1),
                    detT.range(n0, n1),
                    detI.range(n0, n1),
                    sadecomp.getSeries(ComponentType.SeasonallyAdjusted, ComponentInformation.Backcast));
            if (bsa != null) {
                builder.add(bsa, ComponentType.SeasonallyAdjusted, ComponentInformation.Backcast);
            }
        }

        // forecast
        if (nf > 0) {

            TsData all = op(mul, detT.range(n2, n3), detS.range(n2, n3), detI.range(n2, n3), f);
            builder.add(all, ComponentType.Series, ComponentInformation.Forecast);
            TsData ft =
                    op(mul, detT.range(n2, n3), sadecomp.getSeries(ComponentType.Trend, ComponentInformation.Forecast));
            if (ft != null) {
                builder.add(ft, ComponentType.Trend, ComponentInformation.Forecast);
            }
            TsData fs = op(
                    mul, detS.range(n2, n3), sadecomp.getSeries(ComponentType.Seasonal, ComponentInformation.Forecast));
            if (fs != null) {
                builder.add(fs, ComponentType.Seasonal, ComponentInformation.Forecast);
            }
            TsData fi = op(
                    mul,
                    detI.range(n2, n3),
                    sadecomp.getSeries(ComponentType.Irregular, ComponentInformation.Forecast));
            if (fi != null) {
                builder.add(fi, ComponentType.Irregular, ComponentInformation.Forecast);
            }
            TsData fsa = op(
                    mul,
                    detSA.range(n2, n3),
                    detT.range(n2, n3),
                    detI.range(n2, n3),
                    sadecomp.getSeries(ComponentType.SeasonallyAdjusted, ComponentInformation.Forecast));
            if (fsa != null) {
                builder.add(fsa, ComponentType.SeasonallyAdjusted, ComponentInformation.Forecast);
            }
        }

        return builder.build();
    }

    private TsData op(boolean mul, TsData l, TsData... r) {
        if (mul) {
            return TsData.multiply(l, r);
        } else {
            return TsData.add(l, r);
        }
    }

    private TsData inv_op(boolean mul, TsData l, TsData r) {
        if (mul) {
            return TsData.divide(l, r);
        } else {
            return TsData.subtract(l, r);
        }
    }

    public <M> TsData deterministicEffect(
            GeneralLinearModel<M> model, DoubleSeq coefs, TsDomain domain, ComponentType type, boolean transformed) {
        TsData f = deterministicEffect(model, coefs, domain, v -> SaVariable.isRegressionEffect(v, type));
        if (f != null && !transformed) {
            f = model.backTransform(f, type == ComponentType.CalendarEffect);
        }
        return f;
    }
}
