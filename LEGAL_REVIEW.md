# Public release legal review

## Completed for the private 0.2.0 candidate

- [x] Audited SHA-256 `6C88AAA2099CB31B831C58B2C5146627BE3C72F2088C8ADA2A2B0A2409E61799` against the project's 25 Java sources, original locale and pack metadata, three notices and plain manifest. A separate build using only project inputs reproduced all 59 non-directory payloads. The artifact excludes QA probes, game binaries, external mod archives, extracted artwork and mapping data. [Product audit](tools/audit_product.py) · [Asset inventory](ASSET_PROVENANCE.md)
- [x] Reviewed runtime and tool dependencies. The Gradle wrapper, Apache 2.0 license and original Gradle notice are source distribution materials. The wrapper SHA-256 is `3dc39ad650d40f6c029bd8ff605c6d95865d657dbfdeacdb079db0ddfffedf9f`. The private build uses game-provided interfaces and its own indicator geometry. [Dependency notices](THIRD_PARTY_NOTICES.md) · [Gradle hashes](https://gradle.org/release-checksums/)
- [x] Reviewed the author credit and independence statement in the README and packaged metadata. The provisional name also appears in in-game labels, commands and the JAR filename. Review all those locations if the name changes. Preserve the internal mod ID, record keys and saved-world compatibility.

## Publisher decisions before public distribution

- [ ] Confirm the copyright holder and the terms under which the original project will be distributed. The development copyright notice uses MechGaming.
- [ ] Clear the provisional name Lootr4RLCraft for public distribution, obtain any needed permissions, or adopt a distinct name. A non-affiliation statement does not clear the name. [USPTO guidance on likelihood of confusion](https://www.uspto.gov/trademarks/search/likelihood-confusion)
- [ ] Supply the publisher's approved identity and direct contact method. Review the project page, proposed artwork and independence statement against the [Minecraft Usage Guidelines](https://www.minecraft.net/en-us/usage-guidelines).
- [ ] Approve the publication destination and exact JAR after reviewing the technical results. Reaudit any changed package and labels. [Verification report](VERIFICATION.md)
