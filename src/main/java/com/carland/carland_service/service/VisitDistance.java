package com.carland.carland_service.service;

import com.carland.carland_service.entity.ServiceHistory;
import com.carland.carland_service.entity.Visit;
import com.carland.carland_service.entity.VisitServiceLine;

/** Writes visit and history km together with the mile counterpart. */
public final class VisitDistance {

    private VisitDistance() {
    }

    public static void visitKm(Visit visit, Integer km) {
        if (visit == null) {
            return;
        }
        visit.setLastServiceMileage(km);
        visit.setLastServiceMileageMile(DistanceUnits.kmToMile(km));
    }

    public static void visit(Visit visit, DistanceUnits.Distance distance) {
        if (visit == null || distance == null) {
            return;
        }
        visit.setLastServiceMileage(distance.kmInt());
        visit.setLastServiceMileageMile(distance.mileInt());
    }

    public static void lineDoneKm(VisitServiceLine line, Integer km) {
        if (line == null) {
            return;
        }
        line.setDoneKm(km);
        line.setDoneMile(DistanceUnits.kmToMile(km));
    }

    public static void lineNextKm(VisitServiceLine line, Integer km) {
        if (line == null) {
            return;
        }
        line.setNextServiceMileage(km);
        line.setNextServiceMileageMile(DistanceUnits.kmToMile(km));
    }

    public static void historyDoneKm(ServiceHistory history, Integer km) {
        if (history == null) {
            return;
        }
        history.setDoneKm(km);
        history.setDoneMile(DistanceUnits.kmToMile(km));
    }

    public static void historyNextKm(ServiceHistory history, Integer km) {
        if (history == null) {
            return;
        }
        history.setNextServiceMileage(km);
        history.setNextServiceMileageMile(DistanceUnits.kmToMile(km));
    }
}
