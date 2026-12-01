/*
 * To change this template, choose Tools | Templates
 * and open the template in the editor.
 */
package jdplus.tdarima.desktop.plugin.ui;

import java.awt.BorderLayout;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JTabbedPane;
import jdplus.sa.base.api.ComponentDescriptor;
import jdplus.toolkit.base.api.math.Complex;
import jdplus.toolkit.base.core.math.linearfilters.FiniteFilter;
import jdplus.toolkit.desktop.plugin.components.tools.PiView;
import jdplus.toolkit.desktop.plugin.ui.ContinuousDisplayDomain;
import jdplus.toolkit.desktop.plugin.ui.ContinuousInformationProvider;
import jdplus.toolkit.desktop.plugin.ui.FrequencyInformationProvider;

public class PhaseView extends JComponent {

    private final JTabbedPane tabbedpanel_;

    public static class PhaseProvider implements ContinuousInformationProvider {

        private final int period;
        private final FiniteFilter filter[];
        private final String title;
        private final ComponentDescriptor descriptor[];

        public PhaseProvider(int period, FiniteFilter filter[], String title, ComponentDescriptor descriptor[]) {
            this.period = period;
            this.filter = filter;
            this.title = title;
            this.descriptor = descriptor;
        }

        @Override
        public String getInformation() {
            return title;
        }

        @Override
        public String[] getComponents() {
            String[] cmps = new String[descriptor.length];
            for (int i = 0; i < cmps.length; ++i) {
                cmps[i] = descriptor[i].getName();
            }
            return cmps;
        }

        @Override
        public ContinuousDisplayDomain getContinuousDisplayDomain(int npoints) {
            return FrequencyInformationProvider.getDisplayDomain(period, npoints);
        }

        @Override
        public ContinuousDisplayDomain getContinuousDisplayDomain(double lower, double upper, int npoints) {
            return FrequencyInformationProvider.getDisplayDomain(period, lower, upper, npoints);
        }

        @Override
        public boolean isDefined(int cmp) {
            return cmp < descriptor.length;
        }

        @Override
        public double[] getDataArray(int cmp, ContinuousDisplayDomain domain) {
            double[] data = new double[domain.npoints];
            double freq = domain.beg;
            //            double p = 2 * Math.PI / period;
            FiniteFilter ff = filter[cmp];
            for (int j = 0; j < data.length; ++j, freq += domain.step) {
                if (freq == 0) data[j] = Double.NaN;
                else {
                    Complex fr = ff.frequencyResponse(freq);
                    data[j] = Math.atan2(fr.getIm(), fr.getRe()) / freq;
                }
            }
            return data;
        }

        @Override
        public double getData(int cmp, double x) {
            throw new UnsupportedOperationException("Not supported yet."); // Generated from
            // nbfs://nbhost/SystemFileSystem/Templates/Classes/Code/GeneratedMethodBody
        }
    }

    public PhaseView(List<PhaseProvider> providers) {
        tabbedpanel_ = new JTabbedPane();

        for (PhaseProvider provider : providers) {
            PiView filterView = new PiView(provider, 601, 0, Math.PI / provider.period, -3, 3);
            tabbedpanel_.addTab(provider.getInformation(), filterView);
        }
        setLayout(new BorderLayout());
        add(tabbedpanel_, BorderLayout.CENTER);
    }
}
