# DayPulse Living Documentation Rule

Whenever you add, modify, or remove user-facing features, screens, UI controls, widgets, messaging/calling capabilities, settings, or `DayPulseServer` features in this workspace:

1. **Update the Visual UI Plates** in `DayPulse/docs/render_manual_images.js` (update existing annotated screen plates or add new ones so every screen & UI control described in the manual matches the live app).
2. **Update the Product Design Document & User Manual** in `DayPulse/docs/build_product_manual.js` (update sections, tables, instructions, and append an entry to the **Revision History** table + bump `DOC_VERSION`).
3. **Regenerate the Word `.docx` Deliverable** before completing the task:
   ```powershell
   & 'C:\Program Files\nodejs\node.exe' 'd:\AntiGravity\Apps\DevApps\DayPulse\docs\render_manual_images.js'
   & 'C:\Program Files\nodejs\node.exe' 'd:\AntiGravity\Apps\DevApps\DayPulse\docs\build_product_manual.js'
   ```
   This updates `DayPulse/docs/DayPulse_Product_Design_and_User_Manual.docx` and `DayPulse/docs/images/*.png` automatically.
