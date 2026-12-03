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

import static jdplus.toolkit.base.core.regarima.extractors.RegSarimaModelExtractors.NBCAST;
import static jdplus.toolkit.base.core.regarima.extractors.RegSarimaModelExtractors.NFCAST;

import java.util.function.Predicate;
import jdplus.advancedsa.base.api.tdarima.TdArimaDictionaries;
import jdplus.advancedsa.base.core.tdarima.TdDecompositionResults;
import jdplus.advancedsa.base.core.tdarima.TdModellingKernel;
import jdplus.advancedsa.base.core.tdarima.TdModellingResults;
import jdplus.advancedsa.base.core.tdarima.TdResults;
import jdplus.sa.base.api.ComponentType;
import jdplus.sa.base.api.SaDictionaries;
import jdplus.sa.base.api.SaVariable;
import jdplus.sa.base.api.SeriesDecomposition;
import jdplus.toolkit.base.api.dictionaries.Dictionary;
import jdplus.toolkit.base.api.dictionaries.RegressionDictionaries;
import jdplus.toolkit.base.api.information.InformationExtractor;
import jdplus.toolkit.base.api.information.InformationMapping;
import jdplus.toolkit.base.api.modelling.ComponentInformation;
import jdplus.toolkit.base.api.modelling.SeriesInfo;
import jdplus.toolkit.base.api.timeseries.TsData;
import jdplus.toolkit.base.api.timeseries.TsDomain;
import jdplus.toolkit.base.api.timeseries.regression.ModellingUtility;
import jdplus.toolkit.base.api.timeseries.regression.Variable;
import jdplus.toolkit.base.core.regsarima.regular.RegSarimaModel;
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

    private static TsData det(TdModellingResults source, Predicate<Variable> test, TsDomain domain, boolean lp) {
        TdResults tdarima = source.getTdarima();
        if (tdarima == null || !tdarima.isTimeVarying() || source.getPreprocessing() == null) {
            return null;
        }
        return TdModellingKernel.deterministicEffect(
                source.getPreprocessing(), tdarima.finalResults().getCoefficients(), domain, test, true, lp);
    }

    private static TsData outlier(TdModellingResults source, ComponentType type, TsDomain domain) {
        TdResults tdarima = source.getTdarima();
        if (tdarima == null || !tdarima.isTimeVarying() || source.getPreprocessing() == null) {
            return null;
        }
        return TdModellingKernel.deterministicEffect(
                source.getPreprocessing(),
                tdarima.finalResults().getCoefficients(),
                domain,
                v -> ModellingUtility.isOutlier(v) && SaVariable.isRegressionEffect(v, type),
                true,
                false);
    }

    private static TsData det(TdModellingResults source, ComponentType type, TsDomain domain, boolean lpcorr) {
        TdResults tdarima = source.getTdarima();
        if (tdarima == null || !tdarima.isTimeVarying() || source.getPreprocessing() == null) {
            return null;
        }
        return TdModellingKernel.deterministicEffect(
                source.getPreprocessing(),
                tdarima.finalResults().getCoefficients(),
                domain,
                v -> SaVariable.isRegressionEffect(v, type),
                true,
                lpcorr);
    }

    private static TsData reg(TdModellingResults source, ComponentType type, TsDomain domain) {
        TdResults tdarima = source.getTdarima();
        if (tdarima == null || !tdarima.isTimeVarying() || source.getPreprocessing() == null) {
            return null;
        }
        return TdModellingKernel.deterministicEffect(
                source.getPreprocessing(),
                tdarima.finalResults().getCoefficients(),
                domain,
                v -> ModellingUtility.isUser(v) && SaVariable.isRegressionEffect(v, type),
                true,
                false);
    }

    private static String tdarimaItem(String id) {
        return Dictionary.concatenate(TdArimaDictionaries.TDSARIMA, id);
    }

    public TdModellingExtractor() {
        delegate(SaDictionaries.PREPROCESSING, RegSarimaModel.class, source -> source.getPreprocessing());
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
        set(
                RegressionDictionaries.YC,
                TsData.class,
                source -> source.getPreprocessing() == null
                        ? null
                        : source.getPreprocessing().interpolatedSeries(false));
        // All deterministic effects
        set(tdarimaItem(RegressionDictionaries.DET), TsData.class, source -> {
            if (source.getPreprocessing() == null) {
                return null;
            }
            return det(source, v -> true, null, true);
        });
        setArray(tdarimaItem(RegressionDictionaries.DET_F), NFCAST, TsData.class, (source, i) -> {
            if (source.getPreprocessing() == null) {
                return null;
            }
            return det(source, v -> true, source.getPreprocessing().forecastDomain(i), true);
        });
        setArray(RegressionDictionaries.DET_B, NBCAST, TsData.class, (source, i) -> {
            if (source.getPreprocessing() == null) {
                return null;
            }
            return det(source, v -> true, source.getPreprocessing().backcastDomain(i), true);
        });

        // All Outliers effect
        set(tdarimaItem(RegressionDictionaries.OUT), TsData.class, source -> {
            if (source.getPreprocessing() == null) {
                return null;
            }
            return det(source, v -> ModellingUtility.isOutlier(v), null, false);
        });
        setArray(tdarimaItem(RegressionDictionaries.OUT + SeriesInfo.F_SUFFIX), NFCAST, TsData.class, (source, i) -> {
            if (source.getPreprocessing() == null) {
                return null;
            }
            return det(
                    source,
                    source.getPreprocessing() == null ? null : v -> ModellingUtility.isOutlier(v),
                    source.getPreprocessing().forecastDomain(i),
                    false);
        });
        setArray(tdarimaItem(RegressionDictionaries.OUT + SeriesInfo.F_SUFFIX), NFCAST, TsData.class, (source, i) -> {
            if (source.getPreprocessing() == null) {
                return null;
            }
            return det(
                    source,
                    source.getPreprocessing() == null ? null : v -> ModellingUtility.isOutlier(v),
                    source.getPreprocessing().backcastDomain(i),
                    false);
        });
        set(SaDictionaries.OUT_I, TsData.class, source -> outlier(source, ComponentType.Irregular, null));
        setArray(
                SaDictionaries.OUT_I + SeriesInfo.F_SUFFIX,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : outlier(
                                source,
                                ComponentType.Irregular,
                                source.getPreprocessing().forecastDomain(i)));
        setArray(
                SaDictionaries.OUT_I + SeriesInfo.B_SUFFIX,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : outlier(
                                source,
                                ComponentType.Irregular,
                                source.getPreprocessing().backcastDomain(i)));
        set(SaDictionaries.OUT_T, TsData.class, source -> outlier(source, ComponentType.Trend, null));
        setArray(
                SaDictionaries.OUT_T + SeriesInfo.F_SUFFIX,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : outlier(
                                source,
                                ComponentType.Trend,
                                source.getPreprocessing().forecastDomain(i)));
        setArray(
                SaDictionaries.OUT_T + SeriesInfo.B_SUFFIX,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : outlier(
                                source,
                                ComponentType.Trend,
                                source.getPreprocessing().backcastDomain(i)));
        set(SaDictionaries.OUT_S, TsData.class, source -> outlier(source, ComponentType.Seasonal, null));
        setArray(
                SaDictionaries.OUT_S + SeriesInfo.F_SUFFIX,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : outlier(
                                source,
                                ComponentType.Seasonal,
                                source.getPreprocessing().forecastDomain(i)));
        setArray(
                SaDictionaries.OUT_S + SeriesInfo.B_SUFFIX,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : outlier(
                                source,
                                ComponentType.Seasonal,
                                source.getPreprocessing().backcastDomain(i)));

        set(SaDictionaries.REG_I, TsData.class, source -> reg(source, ComponentType.Irregular, null));
        setArray(
                SaDictionaries.REG_I_F,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : reg(
                                source,
                                ComponentType.Irregular,
                                source.getPreprocessing().forecastDomain(i)));
        setArray(
                SaDictionaries.REG_I_B,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : reg(
                                source,
                                ComponentType.Irregular,
                                source.getPreprocessing().backcastDomain(i)));
        set(SaDictionaries.REG_T, TsData.class, source -> reg(source, ComponentType.Trend, null));
        setArray(
                SaDictionaries.REG_T_F,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : reg(
                                source,
                                ComponentType.Trend,
                                source.getPreprocessing().forecastDomain(i)));
        setArray(
                SaDictionaries.REG_T_B,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : reg(
                                source,
                                ComponentType.Trend,
                                source.getPreprocessing().backcastDomain(i)));
        set(SaDictionaries.REG_S, TsData.class, source -> reg(source, ComponentType.Seasonal, null));
        setArray(
                SaDictionaries.REG_S_F,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : reg(
                                source,
                                ComponentType.Seasonal,
                                source.getPreprocessing().forecastDomain(i)));
        setArray(
                SaDictionaries.REG_S_B,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : reg(
                                source,
                                ComponentType.Trend,
                                source.getPreprocessing().backcastDomain(i)));
        set(SaDictionaries.REG_CAL, TsData.class, source -> reg(source, ComponentType.CalendarEffect, null));
        setArray(
                SaDictionaries.REG_CAL_F,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : reg(
                                source,
                                ComponentType.CalendarEffect,
                                source.getPreprocessing().forecastDomain(i)));
        setArray(
                SaDictionaries.REG_CAL_B,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : reg(
                                source,
                                ComponentType.CalendarEffect,
                                source.getPreprocessing().backcastDomain(i)));
        set(SaDictionaries.REG_SA, TsData.class, source -> reg(source, ComponentType.SeasonallyAdjusted, null));
        setArray(
                SaDictionaries.REG_SA_F,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : reg(
                                source,
                                ComponentType.SeasonallyAdjusted,
                                source.getPreprocessing().forecastDomain(i)));
        setArray(
                SaDictionaries.REG_SA_B,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : reg(
                                source,
                                ComponentType.SeasonallyAdjusted,
                                source.getPreprocessing().backcastDomain(i)));
        set(SaDictionaries.REG_Y, TsData.class, source -> reg(source, ComponentType.Series, null));
        setArray(
                SaDictionaries.REG_Y_F,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : reg(
                                source,
                                ComponentType.Series,
                                source.getPreprocessing().forecastDomain(i)));
        setArray(
                SaDictionaries.REG_Y_B,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : reg(
                                source,
                                ComponentType.Series,
                                source.getPreprocessing().backcastDomain(i)));
        set(SaDictionaries.REG_U, TsData.class, source -> reg(source, ComponentType.Undefined, null));
        setArray(
                SaDictionaries.REG_U_F,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : reg(
                                source,
                                ComponentType.Undefined,
                                source.getPreprocessing().forecastDomain(i)));
        setArray(
                SaDictionaries.REG_U_B,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : reg(
                                source,
                                ComponentType.Undefined,
                                source.getPreprocessing().backcastDomain(i)));

        set(
                SaDictionaries.DET_I,
                TsData.class,
                source -> TdModellingExtractor.det(source, ComponentType.Irregular, null, false));
        setArray(
                SaDictionaries.DET_I_F,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : TdModellingExtractor.det(
                                source,
                                ComponentType.Irregular,
                                source.getPreprocessing().forecastDomain(i),
                                false));
        setArray(
                SaDictionaries.DET_I_B,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : TdModellingExtractor.det(
                                source,
                                ComponentType.Irregular,
                                source.getPreprocessing().backcastDomain(i),
                                false));
        set(
                SaDictionaries.DET_T,
                TsData.class,
                source -> TdModellingExtractor.det(source, ComponentType.Trend, null, false));
        setArray(
                SaDictionaries.DET_T_F,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : TdModellingExtractor.det(
                                source,
                                ComponentType.Trend,
                                source.getPreprocessing().forecastDomain(i),
                                false));
        setArray(
                SaDictionaries.DET_T_B,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : TdModellingExtractor.det(
                                source,
                                ComponentType.Trend,
                                source.getPreprocessing().backcastDomain(i),
                                false));
        set(
                SaDictionaries.DET_S,
                TsData.class,
                source -> TdModellingExtractor.det(source, ComponentType.Seasonal, null, true));
        setArray(
                SaDictionaries.DET_S_F,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : TdModellingExtractor.det(
                                source,
                                ComponentType.Seasonal,
                                source.getPreprocessing().forecastDomain(i),
                                false));
        setArray(
                SaDictionaries.DET_S_B,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : TdModellingExtractor.det(
                                source,
                                ComponentType.Seasonal,
                                source.getPreprocessing().backcastDomain(i),
                                false));
        //        set(RegressionDictionaries.YLIN, TsData.class, source -> {
        //            TsData lin = source.linearizedSeries();
        //            TsData s = source.deterministicEffect(
        //                    lin.getDomain(), v -> SaVariable.isRegressionEffect(v, ComponentType.Undefined));
        //            return source.backTransform(TsData.add(lin, s), false);
        //        });
        //        setArray(RegressionDictionaries.YLIN_B, NBCAST, TsData.class, (source, i) -> {
        //            TsData lf = source.linearizedBackcasts(i);
        //            TsData s = source.deterministicEffect(
        //                    lf.getDomain(), v -> SaVariable.isRegressionEffect(v, ComponentType.Undefined));
        //            return source.backTransform(TsData.add(lf, s), false);
        //        });
        //        setArray(RegressionDictionaries.YLIN_F, NFCAST, TsData.class, (source, i) -> {
        //            TsData lf = source.linearizedForecasts(i);
        //            TsData s = source.deterministicEffect(
        //                    lf.getDomain(), v -> SaVariable.isRegressionEffect(v, ComponentType.Undefined));
        //            return source.backTransform(TsData.add(lf, s), false);
        //        });
        //        set(SaDictionaries.YCAL, TsData.class, source -> {
        //            TsData y = source.interpolatedSeries(false);
        //            TsData cal = TdModellingExtractor.det(source, ComponentType.CalendarEffect, null, true);
        //            return source.inv_op(y, cal);
        //        });
        //        setArray(SaDictionaries.YCAL_F, NFCAST, TsData.class, (source, i) -> {
        //            TsDomain fdom = source.forecastDomain(i);
        //            TsData yf = source.forecasts(i).getForecasts();
        //            TsData calf = TdModellingExtractor.det(source, ComponentType.CalendarEffect, fdom, true);
        //            return source.inv_op(yf, calf);
        //        });
        //        setArray(SaDictionaries.YCAL_B, NBCAST, TsData.class, (source, i) -> {
        //            TsDomain bdom = source.backcastDomain(i);
        //            TsData yb = source.backcasts(i).getForecasts();
        //            TsData calb = TdModellingExtractor.det(source, ComponentType.CalendarEffect, bdom, true);
        //            return source.inv_op(yb, calb);
        //        });
        // All calendar effects
        set(
                SaDictionaries.CAL,
                TsData.class,
                source -> TdModellingExtractor.det(source, ComponentType.CalendarEffect, null, true));
        setArray(
                SaDictionaries.CAL_F,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : TdModellingExtractor.det(
                                source,
                                ComponentType.CalendarEffect,
                                source.getPreprocessing().forecastDomain(i),
                                true));
        setArray(
                SaDictionaries.CAL_B,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : TdModellingExtractor.det(
                                source,
                                ComponentType.CalendarEffect,
                                source.getPreprocessing().backcastDomain(i),
                                true));
        // Trading days effects
        set(
                SaDictionaries.TDE,
                TsData.class,
                source -> det(source, v -> ModellingUtility.isDaysRelated(v), null, true));
        setArray(
                SaDictionaries.TDE_F,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : det(
                                source,
                                v -> ModellingUtility.isDaysRelated(v),
                                source.getPreprocessing().forecastDomain(i),
                                true));
        setArray(
                SaDictionaries.TDE_B,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : det(
                                source,
                                v -> ModellingUtility.isDaysRelated(v),
                                source.getPreprocessing().backcastDomain(i),
                                true));
        // All moving holidays effects
        set(
                SaDictionaries.MHE,
                TsData.class,
                source -> det(source, v -> ModellingUtility.isMovingHoliday(v), null, false));
        setArray(
                SaDictionaries.MHE_F,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : det(
                                source,
                                v -> ModellingUtility.isMovingHoliday(v),
                                source.getPreprocessing().forecastDomain(i),
                                false));
        setArray(
                SaDictionaries.MHE_B,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : det(
                                source,
                                v -> ModellingUtility.isMovingHoliday(v),
                                source.getPreprocessing().backcastDomain(i),
                                false));

        // Easter effect
        set(SaDictionaries.EE, TsData.class, source -> det(source, v -> ModellingUtility.isEaster(v), null, false));
        setArray(
                SaDictionaries.EE_F,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : det(
                                source,
                                v -> ModellingUtility.isEaster(v),
                                source.getPreprocessing().forecastDomain(i),
                                false));
        setArray(
                SaDictionaries.EE_B,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : det(
                                source,
                                v -> ModellingUtility.isEaster(v),
                                source.getPreprocessing().backcastDomain(i),
                                false));

        // Other moving holidays effects
        set(
                SaDictionaries.OMHE,
                TsData.class,
                source -> det(
                        source,
                        v -> ModellingUtility.isMovingHoliday(v) && !ModellingUtility.isEaster(v),
                        null,
                        false));
        setArray(
                SaDictionaries.OMHE_F,
                NFCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : det(
                                source,
                                v -> ModellingUtility.isMovingHoliday(v) && !ModellingUtility.isEaster(v),
                                source.getPreprocessing().forecastDomain(i),
                                false));
        setArray(
                SaDictionaries.OMHE_B,
                NBCAST,
                TsData.class,
                (source, i) -> source.getPreprocessing() == null
                        ? null
                        : det(
                                source,
                                v -> ModellingUtility.isMovingHoliday(v) && !ModellingUtility.isEaster(v),
                                source.getPreprocessing().backcastDomain(i),
                                false));
    }

    @Override
    public Class<TdModellingResults> getSourceClass() {
        return TdModellingResults.class;
    }
}
