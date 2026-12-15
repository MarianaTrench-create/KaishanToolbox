package com.kaishantoolbox.app

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import org.opencv.android.OpenCVLoader

class KaishanApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        System.setProperty(
            "org.apache.poi.javax.xml.stream.XMLInputFactory",
            "com.fasterxml.aalto.stax.InputFactoryImpl",
        )
        System.setProperty(
            "org.apache.poi.javax.xml.stream.XMLOutputFactory",
            "com.fasterxml.aalto.stax.OutputFactoryImpl",
        )
        System.setProperty(
            "org.apache.poi.javax.xml.stream.XMLEventFactory",
            "com.fasterxml.aalto.stax.EventFactoryImpl",
        )
        PDFBoxResourceLoader.init(applicationContext)
        check(OpenCVLoader.initLocal()) { "OpenCV 初始化失败" }
    }
}

