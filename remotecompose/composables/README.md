# Horologist RemoteCompose Composables (`:remotecompose:composables`)

`:remotecompose:composables` provides reusable AndroidX **RemoteCompose** UI composables and
expression-driven animation utilities built for Wear OS and multiplatform RemoteCompose documents.

## Components

- **`RemoteAnimatedCounter`**: Multi-digit rolling counter with 5 animation strategies
  (`CounterAnimationStyle`: `DIRECTIONAL_SYNCHRONIZED`, `SHORTEST_PATH`, `STAGGERED_CASCADE`,
  `CARRY_ODOMETER`, `SPRING_OVERSHOOT`) evaluated entirely inside RemoteCompose expressions.
- **`RollingDigitSlot`**: Cylindrical drum-projected single digit (`0..9`) slot with scale and
  edge-alpha falloff.
- **`RemoteStepsPillCard`**: Wear OS Health steps pill card pairing a circular progress ring with
  `RemoteAnimatedCounter`.
- **`RemoteRandomizeCounterCard`** & **`RemoteAnimatedCounterComparisonDemo`**: Interactive
  `rand()`-driven counter cards and side-by-side style comparison demos.
