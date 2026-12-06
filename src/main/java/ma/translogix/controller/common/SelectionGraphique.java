package ma.translogix.controller.common;

import java.util.Objects;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;

/**
 * The bar or slice chosen on one chart, i.e. the filter it applies to the list beside it.
 * Pure state (no node), so it is unit-tested without a display; GraphiqueInteractif draws it.
 *
 * @param <K> what a bar or slice stands for (a status label, a month, an ageing bracket…)
 */
public final class SelectionGraphique<K> {

    /** How a bar or slice is drawn. */
    public enum Etat { NORMALE, SELECTIONNEE, ATTENUEE }

    private final ObjectProperty<K> valeur = new SimpleObjectProperty<>(this, "valeur");

    /** The page listens to it to filter its list (null = no filter). */
    public ObjectProperty<K> valeurProperty() {
        return valeur;
    }

    public K getValeur() {
        return valeur.get();
    }

    /** A click on a bar or slice: filters on it, or removes the filter when it was already the chosen one. */
    public void basculer(K cle) {
        valeur.set(Objects.equals(valeur.get(), cle) ? null : cle);
    }

    public void effacer() {
        valeur.set(null);
    }

    public Etat etat(K cle) {
        if (valeur.get() == null) {
            return Etat.NORMALE;
        }
        return valeur.get().equals(cle) ? Etat.SELECTIONNEE : Etat.ATTENUEE;
    }
}
