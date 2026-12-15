package sweetie.evaware.api.utils.pve;

import java.util.List;
import java.util.Random;

/** Small local behavioural-cloning network. No external runtime or downloaded model. */
public final class ImitationModel {
    public static final int INPUTS = 8, HIDDEN = 20, OUTPUTS = 6;
    private double[][] hidden = new double[HIDDEN][INPUTS + 1];
    private double[][] output = new double[OUTPUTS][HIDDEN + 1];
    public record Example(double[] input, double[] target) {}

    public ImitationModel() {
        Random random = new Random(7291L);
        for (double[] row : hidden) for (int j = 0; j < row.length; j++) row[j] = random.nextGaussian() * .15;
        for (double[] row : output) for (int j = 0; j < row.length; j++) row[j] = random.nextGaussian() * .15;
    }

    public double[] predict(double[] input) { return layer(layer(input, hidden), output); }
    private static double[] layer(double[] input, double[][] weights) {
        double[] result = new double[weights.length];
        for (int i = 0; i < result.length; i++) {
            double sum = weights[i][input.length];
            for (int j = 0; j < input.length; j++) sum += input[j] * weights[i][j];
            result[i] = Math.tanh(sum);
        }
        return result;
    }

    public void train(List<Example> examples, int epochs) {
        if (examples.isEmpty()) throw new IllegalArgumentException("No movement examples");
        Random random = new Random(842L);
        int steps = Math.min(300_000, examples.size() * epochs);
        for (int step = 0; step < steps; step++) {
            Example example = examples.get(random.nextInt(examples.size()));
            double[] h = layer(example.input(), hidden);
            double[] prediction = layer(h, output);
            double[] dh = new double[HIDDEN];
            for (int i = 0; i < OUTPUTS; i++) {
                double error = (prediction[i] - example.target()[i]) * (1 - prediction[i] * prediction[i]);
                for (int j = 0; j < HIDDEN; j++) dh[j] += error * output[i][j];
                for (int j = 0; j < HIDDEN; j++) output[i][j] -= .015 * error * h[j];
                output[i][HIDDEN] -= .015 * error;
            }
            for (int i = 0; i < HIDDEN; i++) {
                double error = dh[i] * (1 - h[i] * h[i]);
                for (int j = 0; j < INPUTS; j++) hidden[i][j] -= .015 * error * example.input()[j];
                hidden[i][INPUTS] -= .015 * error;
            }
        }
    }

    public double loss(List<Example> examples) {
        double loss = 0;
        for (Example example : examples) {
            double[] prediction = predict(example.input());
            for (int i = 0; i < OUTPUTS; i++) loss += Math.pow(prediction[i] - example.target()[i], 2);
        }
        return loss / Math.max(1, examples.size() * OUTPUTS);
    }

    public boolean valid() { return validLayer(hidden, HIDDEN, INPUTS + 1) && validLayer(output, OUTPUTS, HIDDEN + 1); }
    private static boolean validLayer(double[][] layer, int rows, int columns) {
        if (layer == null || layer.length != rows) return false;
        for (double[] row : layer) {
            if (row == null || row.length != columns) return false;
            for (double weight : row) if (!Double.isFinite(weight) || Math.abs(weight) > 100) return false;
        }
        return true;
    }
}
