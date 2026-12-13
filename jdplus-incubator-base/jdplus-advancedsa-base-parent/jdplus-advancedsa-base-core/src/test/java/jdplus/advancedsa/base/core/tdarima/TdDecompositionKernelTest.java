/*
 * Copyright 2025 JDemetra+.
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

import java.util.Map;
import java.util.function.IntFunction;
import jdplus.advancedsa.base.api.tdarima.Orders;
import jdplus.advancedsa.base.api.tdarima.TdEstimationSpec;
import jdplus.advancedsa.base.api.tdarima.TdSarimaSpec;
import jdplus.toolkit.base.api.data.DoubleSeq;
import jdplus.toolkit.base.api.information.InformationExtractors;
import jdplus.toolkit.base.api.processing.ProcessingLog;
import jdplus.toolkit.base.api.timeseries.TsData;
import jdplus.toolkit.base.core.arima.ArimaModel;
import jdplus.toolkit.base.core.math.linearfilters.BackFilter;
import jdplus.toolkit.base.core.math.matrices.FastMatrix;
import jdplus.toolkit.base.core.ssf.ISsfLoading;
import jdplus.toolkit.base.core.ssf.akf.AkfToolkit;
import jdplus.toolkit.base.core.ssf.akf.QAugmentation;
import jdplus.toolkit.base.core.ssf.arima.SsfUcarima;
import jdplus.toolkit.base.core.ssf.composite.CompositeSsf;
import jdplus.toolkit.base.core.ssf.dk.DkToolkit;
import jdplus.toolkit.base.core.ssf.univariate.DefaultSmoothingResults;
import jdplus.toolkit.base.core.ssf.univariate.SsfData;
import jdplus.toolkit.base.core.ucarima.UcarimaModel;
import jdplus.tramoseats.base.core.seats.BurmanEstimates;
import org.junit.jupiter.api.Test;
import tck.demetra.data.Data;

/**
 * @author Jean Palate
 */
public class TdDecompositionKernelTest {

    public TdDecompositionKernelTest() {}

    @Test
    public void testDetails() {

        Orders arima = Orders.airline();
        TdSarimaSpec modelspec = TdSarimaSpec.builder()
                .orders(arima)
                .vTheta(true)
                .vBtheta(true)
                //                .vVar(true)
                .build();
        TdEstimationSpec spec = TdEstimationSpec.builder()
                .parametrization(TdEstimationSpec.Parametrization.MEAN_DELTA)
                .build();

        TdSarimaMapping.ParametersDetails details =
                new TdSarimaMapping.ParametersDetails(modelspec, spec.getParametrization());
        System.out.println(details);
        modelspec = modelspec.toBuilder().vVar(true).build();
        details = new TdSarimaMapping.ParametersDetails(modelspec, spec.getParametrization());
        System.out.println(details);
        arima = arima.toBuilder().p(3).build();
        modelspec = modelspec.toBuilder().orders(arima).build();
        details = new TdSarimaMapping.ParametersDetails(modelspec, spec.getParametrization());
        System.out.println(details);
        modelspec = modelspec.toBuilder().vVar(false).build();
        details = new TdSarimaMapping.ParametersDetails(modelspec, spec.getParametrization());
        System.out.println(details);
    }

    @Test
    public void testAirline() {
        TsData[] s = Data.retail_us();

        TdSarimaSpec tspec = TdSarimaSpec.builder()
                .vTheta(true)
                .vBtheta(true)
                //                .vVar(true)
                .orders(Orders.airline())
                .build();

        TdEstimationSpec spec = TdEstimationSpec.builder()
                .parametrization(TdEstimationSpec.Parametrization.MEAN_DELTA)
                .simplificationThreshold(0)
                .tdspec(tspec)
                .build();

        long t0 = System.currentTimeMillis();
        for (int i = 0; i < s.length; ++i) {
            spec = spec.withTdspec(tspec);
            TdKernel kernel = TdKernel.of(spec);
            TdResults result =
                    kernel.process(s[i].getValues(), s[i].getAnnualFrequency(), false, null, ProcessingLog.dummy());
            if (result.isTimeVarying()) {
                result.getData("final.regression.effect", double[].class);
            }
            //
            // System.out.print(result.getStart().getLikelihood().getLogLikelihood());
            // System.out.print('\t');
            //
            // System.out.println(result.finalResults().getLikelihood().getLogLikelihood());
            //            System.out.print('\t');
            //            System.out.print(result.getStart().getLikelihood().getLogLikelihood());
            //            System.out.print('\t');
            //            System.out.print(result.getLtdResults().size());
            //            System.out.print('\t');
            //            System.out.print(result.getStart().parameters());
            //            StatisticalTest test = result.finalResults(). .getStationaryTest();
            //            System.out.print(test == null ? Double.NaN : test.getPvalue());
            //            System.out.print('\t');
            //            System.out.print(result.getLtd().getLikelihoodRatioTest().getPvalue());
            //            System.out.print('\t');
            //            System.out.print(s[i].length());
            //            System.out.print('\t');
            //
            //            System.out.println(result.getMax().getScore());
            //
            //            DoubleSeq t = DoublesMath.divide(result.getLtd().getParameters(),
            // result.getLtd().getParametersCovariance().diagonal().sqrt());
            //            System.out.println();
            //            DoubleSeq t = result.finalResults().getParameters();
            //            System.out.println(t);
        }
        long t1 = System.currentTimeMillis();
        System.out.println(t1 - t0);
    }

    @Test
    public void test311011() {
        InformationExtractors.reloadExtractors();
        TsData[] s = Data.retail_us();
        Orders airline = Orders.airline();
        Orders aspec = airline.toBuilder().p(3).build();
        TdSarimaSpec tspec = TdSarimaSpec.builder()
                .vTheta(true)
                .vBtheta(true)
                .vPhi(true)
                .orders(aspec)
                .build();

        TdEstimationSpec spec = TdEstimationSpec.builder()
                .parametrization(TdEstimationSpec.Parametrization.MEAN_DELTA)
                .simplificationThreshold(0)
                .tdspec(tspec)
                .build();

        long t0 = System.currentTimeMillis();
        for (int i = 0; i < s.length; ++i) {
            spec = spec.withTdspec(tspec);
            TdKernel kernel = TdKernel.of(spec);
            TdResults result =
                    kernel.process(s[i].getValues(), s[i].getAnnualFrequency(), false, null, ProcessingLog.dummy());
            //
            // System.out.print(result.initialResults().getLikelihood().getLogLikelihood());
            //            System.out.print('\t');
            //
            // System.out.print(result.finalResults().getLikelihood().getLogLikelihood());
            //            System.out.print('\t');
            //            System.out.print(result.getStart().getLikelihood().getLogLikelihood());
            //            System.out.print('\t');
            //            System.out.print(result.getLtdResults().size());
            //            StatisticalTest test = result.getLtd().getStationaryTest();
            //            System.out.print('\t');
            //            System.out.print(test == null ? Double.NaN : test.getPvalue());
            //            System.out.print('\t');
            //            System.out.println(result.getLtd().getLikelihoodRatioTest().getPvalue());
            //            System.out.println(result.getStart().parameters());
            //            System.out.println(result.getModel().getP0());
            //            System.out.println(result.getModel().getP1());
            //
            //            System.out.println(result.getMax().getParameters());
            //            System.out.println(result.getMax().getScore());
            //
            //            DoubleSeq t = DoublesMath.divide(result.getMax().getParameters(),
            // result.getMax().asymptoticCovariance().diagonal().sqrt());
            //            System.out.println();
            //            //            System.out.println(t);
        }
        long t1 = System.currentTimeMillis();
        System.out.println(t1 - t0);
    }

    public static void main2(String[] args) {
        TsData s = Data.TS_PROD;
        Orders airline = Orders.airline();
        TdSarimaSpec tspec = TdSarimaSpec.builder()
                .orders(airline)
                .vTheta(true)
                .vBtheta(true)
                .build();
        TdEstimationSpec spec = TdEstimationSpec.builder()
                .parametrization(TdEstimationSpec.Parametrization.MEAN_DELTA)
                .tdspec(tspec)
                .build();

        TdKernel kernel = TdKernel.of(spec);

        TdResults result = kernel.process(s.getValues(), s.getAnnualFrequency(), false, null, ProcessingLog.dummy());
        Map<String, Class> dic = result.getDictionary();
        for (String e : dic.keySet()) {
            System.out.println(e);
        }
    }

    private static final double[] IR = new double[] {
        8.82, 7.42, 6.43, 6.33, 6.75, 6.3, 6.25, 7.06, 7.61, 7.89, 7.23, 6.84, 6.56, 5.57, 5.68, 5.87, 5.52, 6.11, 6.31,
        5.9, 5.7, 5.58, 5.3, 5.19, 4.76, 5.11, 5.15, 5.16, 5.05, 5.73, 5.64, 5.7, 6.2, 6.45, 6.96, 6.93, 6.95, 7.25,
        7.25, 7.18, 7.38, 7.84, 8.24, 8.56, 8.44, 8.96, 9.84, 11.15, 11.28, 11.09, 10.62, 10.47, 10.34, 10.44, 9.98,
        10.23, 10.86, 12.01, 13.83, 13.97, 13.42
    };

    public static void main(String[] args) {
        int n = IR.length;
        System.out.println(DoubleSeq.of(IR));

        UcarimaModel ucm = ucm2();
        BurmanEstimates burman = BurmanEstimates.builder()
                .ucarimaModel(ucm)
                .data(DoubleSeq.of(IR))
                .build();
        DoubleSeq cmp0 = burman.estimates(0, true);
        DoubleSeq cmp1 = burman.estimates(1, true);
        System.out.println(cmp0);
        System.out.println(cmp1);

        CompositeSsf ssf = SsfUcarima.of(ucm);
        DefaultSmoothingResults sr = DkToolkit.smooth(ssf, new SsfData(IR), false, false);
        // compute KS
        int[] pos = ssf.componentsPosition();
        System.out.println(sr.getComponent(pos[0]));
        System.out.println(sr.getComponent(pos[1]));

        FastMatrix Rwk = tdwk(DoubleSeq.of(IR), i -> ucm2(i));
        System.out.println(Rwk);

        FastMatrix Rkf = tdkf(DoubleSeq.of(IR), i -> ucm2(i));
        System.out.println(Rkf);

        long t0 = System.currentTimeMillis();
        for (int j = 0; j < 10000; ++j) {
            tdwk(DoubleSeq.of(IR), i -> ucm2(i));
        }
        long t1 = System.currentTimeMillis();
        for (int j = 0; j < 10000; ++j) {
            tdkf(DoubleSeq.of(IR), i -> ucm2(i));
        }
        long t2 = System.currentTimeMillis();

        System.out.println(t1 - t0);
        System.out.println(t2 - t1);
    }

    private static ArimaModel ma() {
        double th = 1;
        return new ArimaModel(BackFilter.ONE, BackFilter.D1, BackFilter.ofInternal(1, th), 0.562109);
    }

    private static ArimaModel ma2() {
        double th = 0.4995;
        return new ArimaModel(BackFilter.ONE, BackFilter.D1, BackFilter.ofInternal(1, th), 1);
    }

    private static ArimaModel ma(int t) {
        double th = 0.3634 + 0.0095 * (t - 28.5);
        return new ArimaModel(BackFilter.ONE, BackFilter.D1, BackFilter.ofInternal(1, th), 0.2037);
    }

    private static UcarimaModel ucm2(int t) {
        return UcarimaModel.builder().add(ma(t)).build().setVarianceMax(-1, false);
    }

    private static UcarimaModel ucm() {

        return UcarimaModel.builder()
                .add(ma())
                .add(ArimaModel.whiteNoise(0.06263))
                .build();
    }

    private static UcarimaModel ucm2() {

        return UcarimaModel.builder().add(ma2()).build().setVarianceMax(-1, false);
    }

    private static FastMatrix tdwk(DoubleSeq data, IntFunction<UcarimaModel> models) {
        UcarimaModel ucm = models.apply(0);
        FastMatrix R = FastMatrix.make(ucm.getComponentsCount(), data.length());
        for (int i = 0; i < data.length(); ++i) {
            CompositeSsf ssf = SsfUcarima.of(ucm2(i));
            DefaultSmoothingResults sr = DkToolkit.smooth(ssf, new SsfData(IR), false, false);
            int[] pos = ssf.componentsPosition();
            for (int j = 0; j < pos.length; ++j) {
                R.set(j, i, sr.getComponent(pos[j]).get(i));
            }
        }
        return R;
    }

    private static FastMatrix tdkf(DoubleSeq data, IntFunction<UcarimaModel> models) {
        int n = data.length();
        UcarimaModel ucm = models.apply(0);
        FastMatrix R = FastMatrix.make(ucm.getComponentsCount(), n);
        CompositeSsf tdssf = TdSsfUcarima.of(IR.length, i -> ucm2(i));
        int[] dim = tdssf.componentsDimension();
        DefaultSmoothingResults S =
                AkfToolkit.smooth(tdssf, new SsfData(IR), false, false, false, QAugmentation.QType.QR);
        for (int i = 0, k = 0; i < dim.length; ++i) {
            ISsfLoading loading = tdssf.loading(i);
            for (int j = 0; j < n; ++j) {
                R.set(i, j, loading.ZX(j, S.a(j).extract(k, dim[i])));
            }
            k += dim[i];
        }
        return R;
    }
}
