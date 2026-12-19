package fun.aloyenz.stfr.reactor.experiment;

import fun.aloyenz.stfr.reactor.control.StfrShieldControl;

/** Instantaneous STFR loads. Speed is signed core RPM, pressure is core pressure. */
public record ShieldLoad(double mssr, double pressure, double spin, double rigidity) {

    public static ShieldLoad at(double rpm, double p) {
        double speed = Math.abs(rpm);
        double relief = Math.floor(speed / 2500);
        return new ShieldLoad(relief, Math.max(0, Math.floor(p / 60000) - relief),
                Math.floor(speed / 4000) + Math.max(0, Math.floor(speed / 200) - 800),
                Math.max(0, Math.floor((1000000 - p) / 1000)));
    }

    public double total() {
        return pressure + spin + rigidity;
    }

    public double advance(double shield, int working, double coverage) {
        return StfrShieldControl.advance(shield, total(), working, coverage);
    }
}
