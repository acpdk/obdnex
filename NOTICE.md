# Third-party data

- `app/src/main/assets/vin.json` is derived from the World Manufacturer Identifier list of the Wikibooks book
  [Vehicle Identification Numbers](https://en.wikibooks.org/wiki/Vehicle_Identification_Numbers_(VIN_codes)),
  licensed under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), and is distributed under the same license.

- `app/src/main/assets/sensors.json` is derived from [OBDb/SAEJ1979](https://github.com/OBDb/SAEJ1979),
  licensed under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), and is distributed under the same license.
- `app/src/main/assets/vin_patterns.tsv` is derived from the NHTSA [vPIC](https://vpic.nhtsa.dot.gov) database,
  a public domain work of the U.S. government. Rebuild it with `python3 tools/vin/patterns.py`.
- `app/src/main/assets/models.txt` lists the OBDb vehicle names used for the model picker.
- `app/src/main/assets/vehicles.jsonl` is derived from the vehicle signal sets of [OBDb](https://github.com/OBDb),
  licensed under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), and is distributed under the same license.
  Rebuild it with `python3 tools/obdb/build.py`.
- `app/src/data/faults.jsonl` is derived from [OBDex](https://github.com/foerbsnavi/OBDex), released under CC0 1.0. The build splits it into `faults/` assets.

# Third-party fonts

- `app/src/main/res/font/hanken_grotesk_*.ttf`: Hanken Grotesk, Copyright The Hanken Grotesk Project Authors, SIL Open Font License 1.1.
- `app/src/main/res/font/ibm_plex_mono_500.ttf`: IBM Plex Mono, Copyright IBM Corp., SIL Open Font License 1.1.

Full license text: https://openfontlicense.org

# Third-party code

- USB cable adapters use [usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android) by mike wakerly
  and contributors, licensed under the MIT License.
