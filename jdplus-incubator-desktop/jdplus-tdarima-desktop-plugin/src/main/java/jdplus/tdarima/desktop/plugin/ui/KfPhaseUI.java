/*
 * To change this template, choose Tools | Templates
 * and open the template in the editor.
 */
package jdplus.tdarima.desktop.plugin.ui;

import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import jdplus.sa.base.api.ComponentDescriptor;
import jdplus.toolkit.base.core.math.linearfilters.FiniteFilter;
import jdplus.toolkit.base.core.math.matrices.FastMatrix;
import jdplus.toolkit.base.core.math.matrices.MatrixStorage;
import jdplus.toolkit.desktop.plugin.html.HtmlFragment;
import jdplus.toolkit.desktop.plugin.ui.processing.ItemUI;
import jdplus.toolkit.desktop.plugin.ui.processing.TsViewToolkit;

/**
 *
 * @author Jean Palate
 */
public class KfPhaseUI implements ItemUI<KfPhaseUI.Information> {

    @lombok.Value
    public static class Information {

        int period;
        MatrixStorage weights;
        ComponentDescriptor[] descriptors;
        int[] items;
        String[] itemsName;
    }

    @Override
    public JComponent getView(KfPhaseUI.Information information) {
        try {
            List<PhaseView.PhaseProvider> providers = new ArrayList<>();
            int ncmps = 0;
            for (int j = 0; j < information.getDescriptors().length; ++j) {
                if (information.getDescriptors()[j].isLowFrequency()) {
                    ++ncmps;
                }
            }
            ComponentDescriptor[] ndesc = new ComponentDescriptor[ncmps];
            for (int j = 0, k = 0; k < ncmps; ++j) {
                ComponentDescriptor desc = information.getDescriptors()[j];
                if (desc.isLowFrequency()) {
                    ndesc[k++] = desc;
                }
            }
            for (int i = 0; i < information.getItems().length; ++i) {
                FiniteFilter[] filters = new FiniteFilter[ncmps];
                int item = information.getItems()[i];
                for (int j = 0, k = 0; k < ncmps; ++j) {
                    ComponentDescriptor descriptor = information.getDescriptors()[j];
                    if (descriptor.isLowFrequency()) {
                        int component = descriptor.getComponent();
                        boolean signal = descriptor.isSignal();
                        FastMatrix matrix = information.getWeights().matrix(component);
                        double[] w = matrix.column(item).toArray();
                        if (!signal) {
                            for (int l = 0; l < w.length; ++l) {
                                w[l] = -w[l];
                            }
                            w[item] += 1;
                        }

                        filters[k++] = FiniteFilter.ofInternal(w, -item);
                    }
                }
                PhaseView.PhaseProvider provider =
                        new PhaseView.PhaseProvider(information.period, filters, information.itemsName[i], ndesc);
                providers.add(provider);
            }
            return new PhaseView(providers);
        } catch (Exception err) {
            return TsViewToolkit.getHtmlViewer(new HtmlFragment("Unable to compute the final estimators"));
        }
    }
}
