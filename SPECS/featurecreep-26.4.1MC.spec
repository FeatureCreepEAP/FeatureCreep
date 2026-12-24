Name:           featurecreep
Version:        12.4
Release:        26.4.1MC.fc12
Summary:        FeatureCreep 12.4 implementation for Minecraft 26.4.1
License:        JSharp4Life Licence 1
URL:            https://featurecreepmc.downwithamerica.com/
Source0:        https://featurecreepmc.downwithamerica.com/src/
BuildRequires:  java-25,maven
Requires:       featurecreep-loader=12.4,featurecreep-api=12.4,featurecreep-bootstrap=12.4
Main-Class:

%description
FeatureCreep 12.4 target package for Minecraft 26.4.1.

%prep

%build
build_universal SOURCES/fc-super-bridge SOURCES/26.4MC
buildfpm SOURCES/26.4MC --outer SOURCES/fc-super-bridge/target/universal.jar --nested SOURCES/26.4MC/target/*-forge.jar

%install

%files

%changelog
* Fri Sep 25 2026 asbestosstar
- Updated for FeatureCreep 12 and Minecraft 26.4 (26.4-snapshot1).
