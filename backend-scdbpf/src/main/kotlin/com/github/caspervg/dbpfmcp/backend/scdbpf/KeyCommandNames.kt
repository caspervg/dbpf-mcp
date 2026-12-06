package com.github.caspervg.dbpfmcp.backend.scdbpf

/**
 * Names of the commands that the city view (cSC4View3DWin) registers with the command server. Source: the
 * _commandTable of the Mac i386 binary (0x00abc800), as Open City Builder ports it in native/src/sc4/View3DWin.cpp.
 * The region view and general tables have no known names yet.
 */
internal object KeyCommandNames {
    val byId: Map<Long, String> = mapOf(
        0x6A935C34L to "ToggleGodPanel", 0x6A935CA4L to "ToggleMayorPanel", 0x6A935CA8L to "ToggleMySimPanel",
        0x6A935CABL to "ToggleOptionsPanel", 0x6A935CADL to "SimSpeedPause", 0x6A935CB0L to "SimSpeedSlow",
        0x6A935CB2L to "SimSpeedMedium", 0x6A935CB5L to "SimSpeedFast", 0x6A935CB7L to "ZoomIn",
        0x6A935CBAL to "ZoomOut", 0x6A935CBDL to "Zoom0", 0x6A935CBFL to "Zoom1",
        0x6A935CC2L to "Zoom2", 0x6A935CC4L to "Zoom3", 0x6A935CC7L to "Zoom4",
        0x2BCBD5F1L to "Zoom5", 0x6A935CC9L to "RotateCW", 0x6A935CCCL to "RotateCCW",
        0x6A935CD5L to "RotateLotCW", 0x6A935CD1L to "RotateLotCCW", 0x6A935CD8L to "ScrollLeft",
        0x2A9484DAL to "ScrollLeftOnce", 0x2A948275L to "ScrollLeftStop", 0x6A935CDDL to "ScrollUp",
        0x2A9484F2L to "ScrollUpOnce", 0x2A948272L to "ScrollUpStop", 0x6A935CE0L to "ScrollRight",
        0x2A9484FFL to "ScrollRightOnce", 0x2A94826EL to "ScrollRightStop", 0x6A935CE2L to "ScrollDown",
        0x2A94850BL to "ScrollDownOnce", 0x2A94826BL to "ScrollDownStop", 0x6A935CE5L to "CenterOnCursor",
        0x6A935CE8L to "ToggleGridVisibility", 0x6A935CF1L to "Cancel", 0x6A935CF3L to "QueryTool",
        0x6A935CF4L to "TrafficQueryTool", 0x6A935CF7L to "ZoneLowResidentialTool", 0x6A935D0BL to "ZoneMediumResidentialTool",
        0x6A935D0EL to "ZoneHighResidentialTool", 0x6A935D11L to "ZoneLowCommercialTool", 0x6A935D17L to "ZoneMediumCommercialTool",
        0x6A935D1AL to "ZoneHighCommercialTool", 0x6A935D1DL to "ZoneAgriculturalTool", 0x6A935D25L to "ZoneMediumIndustrialTool",
        0x6A935D2BL to "ZoneHighIndustrialTool", 0x6A935D28L to "ZoneLandfillTool", 0x6A935D2EL to "DeZoneTool",
        0x6A935D36L to "DemolishTool", 0x6A935D39L to "DispatchFireTool", 0xCA935DBDL to "DispatchPoliceTool",
        0x6A935DC0L to "RoadTool", 0x6A935DC2L to "StreetTool", 0x6A935DC5L to "HighwayTool",
        0x6B730F78L to "AvenueTool", 0x6A935DC9L to "PlaceBusStopTool", 0x6A935DDAL to "RailTool",
        0x2B79E72BL to "LightRailTool", 0x6A935DDDL to "PlacePassengerDepotTool", 0x6A935DDFL to "PlaceFreightDepotTool",
        0x2BFE11C9L to "PlaceLightRailStationTool", 0x6A935DE3L to "SubwayTool", 0x6A935DE6L to "PlaceSubwayStationTool",
        0x6A935DEBL to "PowerLinesTool", 0x6A935DEEL to "PipesTool", 0x6A935DF1L to "PlaceSmallPoliceStationTool",
        0x6A935DF4L to "PlaceLargePoliceStationTool", 0x2BFE0BEAL to "PlacePoliceKioskTool", 0x6A935DF7L to "PlaceJailTool",
        0x6A935DFAL to "PlaceSmallFireStationTool", 0x6A935DFDL to "PlaceLargeFireStationTool", 0x6A935E0AL to "PlaceClinicTool",
        0x6A935E0DL to "PlaceHospitalTool", 0x6A935E14L to "PlaceElementarySchoolTool", 0x6A935E11L to "PlaceHighSchoolTool",
        0x6A935E17L to "PlaceCollegeTool", 0x2BFE1095L to "PlaceFerryTerminalTool", 0xEC3E82F8L to "PlaceLotTool",
        0x6A935E1EL to "EnableDayOnly", 0x6A935E21L to "EnableNightOnly", 0x6A935E27L to "EnableDayAndNight",
        0x6A935E2AL to "OpenPlayOptionsDialog", 0x6A935E2DL to "OpenGraphicOptionsDialog", 0x6A935E34L to "OpenAudioOptionsDialog",
        0x6A935E45L to "OpenPhotoAlbumDialog", 0x6A935E4BL to "OpenSnapshotDialog", 0x6A935E36L to "SaveCity",
        0x6A935E37L to "SaveCityQuick", 0x6A935E39L to "QuitCity", 0x6A935E3CL to "QuitGame",
        0x6A935E3FL to "ToggleUIVisibility", 0x2A9496C9L to "OpenCheatCodeDialog", 0x2A94A04BL to "ToggleTerrainContourDisplay",
        0x2A94A5B6L to "OpenObliterateCityDialog", 0x6AA9FE51L to "SetExpandedToolTips", 0x0B980581L to "SignTool",
        0x0B980587L to "LabelTool", 0x6B98058AL to "ToggleSignsAndLabels", 0xABCDEE11L to "DemolishSignsAndLabels",
        0x6A9391A0L to "FullScreenRefresh", 0x6A9753EAL to "PauseAnimation", 0x6A9753EDL to "StepAnimation",
        0x6A9757C2L to "RegionBitmapLoad", 0xCAB22C64L to "AnimationRecorder",
    )
}
