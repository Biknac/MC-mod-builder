Universal Slabs v1.1.0 (Minecraft 1.21.1, NeoForge, Java 21, Mojmap)
====================================================================

Що виправлено у v1.1.0:
  1. Вертикальне накладання (stacking) поверх блоків на напівблоках:
     - SlabCapBlock(offset=1) тепер оновлюється до SlabHostBlock у режимі capBacked=true,
       тому будь-які блоки (колоди, дошки, двері, ліхтарі, редстоун, саджанці, ліжка),
       предмети (Shift + ПКМ) і сутності ставляться ВПРИТУЛ на y + 1.5 без півблокового розриву.
     - Працює ланцюжкове накладання на довільну висоту (плита -> колода -> колода -> ліхтар).
     - Ламання нижньої частини (або блока під нею) каскадно прибирає верхні capBacked-блоки
       без зависання в повітрі та залишає базовий напівблок цілим.
     - Ламання верхнього блока повертає SlabCapBlock(offset=1) на місце.
     - Для скринь, печей і верстаків звичайний ПКМ відкриває GUI; Shift + ПКМ ставить блок зверху.
  2. Виправлення чорних граней, AO-артефактів і текстур:
     - На SlabHostBlock і SlabCapBlock перевизначено getShadeBrightness (1.0F),
       propagatesSkylightDown (true) і useShapeForLightOcclusion (false), щоб повноблоковий
       VoxelShape не затемнював сусідів і власні грані до чорного.
     - SlabHostRenderer переведено з tesselateBlock (chunk AO, який брав світло 0 усередині
       сусідніх блоків) на modelRenderer.renderModel із Sheets.cutoutBlockSheet() /
       Sheets.translucentCullBlockSheet(), коректним BlockColors (редстоун, трава, подвійні
       рослини) та безпечним розрахунком світла computeSafeLight.

Як зібрати .jar:
  1. Розпакуйте архів в окрему папку (наприклад, C:\mods\universalslabs).
  2. Відкрийте папку в IntelliJ IDEA -> Gradle -> Tasks -> build -> build
     (або скопіюйте gradlew, gradlew.bat і gradle/ з NeoForge 1.21.1 MDK та запустіть build.bat).
  3. Замініть старий .jar у папці mods тестового профілю на build\libs\universalslabs-1.1.0.jar.
