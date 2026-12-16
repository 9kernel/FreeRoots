# Routing

Nearest Neighbor plus 2-opt estimates a useful stop order offline using geographic distances. Priority and selection order are also available. Walking, cycling and driving have separate illustrative speed assumptions. The route can finish at the final stop or return to the start. Water capacity and time spent per stop are entered by the user.

BRouter on the device can return geometry for the planned stops if installed with a matching service profile and regional segments. BRouter's MIT-licensed service contract is documented under third-party notices. The alternative online provider accepts an explicitly configured BRouter-compatible HTTPS endpoint and requires confirmation before sending coordinates. No demo server is included. The app also opens a selected external navigator and provides distance and compass guidance without a map.

Routes returned by a provider are distinguished from straight-line estimates. Stop ordering uses local distance or care priorities even when a provider returns detailed road/trail geometry. Field mode requires a user action before logging a visit, changing health, recording watering or completing a stop.

[BRouter project](https://github.com/abrensch/brouter) · [BRouter Android service](https://github.com/abrensch/brouter/blob/master/docs/developers/android_service.md)
