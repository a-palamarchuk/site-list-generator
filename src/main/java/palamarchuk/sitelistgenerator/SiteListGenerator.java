package palamarchuk.sitelistgenerator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.CommandLineParser;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.HelpFormatter;
import org.apache.commons.cli.Options;
import org.apache.commons.cli.ParseException;

import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.util.HashSet;
import java.util.Optional;

public class SiteListGenerator {
    private static final String SCRAPED = "scraped";
    private static final String VISITED = "visited";
    private static final String ORDER = "order";
    public static final String HELP = "help";
    public static final String SITE_LIST = "site-list";

    public static void main(String[] args) throws Exception {
        new SiteListGenerator().run(args);
    }
    private void run(String[] args) throws Exception {
        var optionsOpt = parseOptions(args);
        if (optionsOpt.isEmpty()) {
            return;
        }
        var options = optionsOpt.get();
        ObjectMapper mapper = new ObjectMapper();
        JsonNode root = mapper.readTree(options.visitedSites);

        var visitedSites = new HashSet<String>();
        root.fieldNames().forEachRemaining(visitedSites::add);
        println("Loaded " + visitedSites.size() + " visited web sites");

//        TODO parse scraped
//        TODO add to git
        println("Result: " + root);
        println("Node type: " + visitedSites);

    }

    private Optional<SLGOptions> parseOptions(String[] args) throws IOException {
        var options = createOptions();
        try {
            CommandLine cl = ((CommandLineParser) new DefaultParser()).parse(options, args);
            if (cl.hasOption(HELP)) {
                printHelp(options);
                return Optional.empty();
            }

            var o = new SLGOptions();
            if (cl.hasOption(SCRAPED)) {
                String fileName = cl.getOptionValue(SCRAPED);
                o.scrapedPlaces = new FileReader(fileName);
                println("Loading Google Map scraping results from " + fileName);
            } else {
                printError("The parameter \"" + SCRAPED + "\" is required.", options);
                return Optional.empty();
            }

            if (cl.hasOption(VISITED)) {
                String fileName = cl.getOptionValue(VISITED);
                o.visitedSites = new FileReader(fileName);
                println("Loading visited web sites from " + fileName);
            } else {
                printError("The parameter \"" + VISITED + "\" is required.", options);
                return Optional.empty();
            }

            if (cl.hasOption(SITE_LIST)) {
                String fileName = cl.getOptionValue(SITE_LIST);
                o.siteList = new FileWriter(fileName);
                println("Writing sites to visit to " + fileName);
            } else {
                printError("The parameter \"" + SITE_LIST + "\" is required.", options);
                return Optional.empty();
            }

            return Optional.of(o);
        } catch (ParseException e) {
            println("Command line parsing failure: " + e.getMessage());
            return Optional.empty();
        }
    }

    private static Options createOptions() {
        var options = new Options();
        options.addOption("s", SCRAPED, true, "JSON file name with the output of the APIFY Google "
                + "Maps Scraper. Required.");
        options.addOption("v", VISITED, true,"JSON file name with the output of the VisitLogger "
                + "browser extension with a list of already visited sites. Required. The already "
                + "visited sites in the Scraper output will be skipped.");
        options.addOption("o", ORDER, true, "If specified the place entries in the output HTML "
                + "file should be ordered by a distance to the specified coordinates. Optional. "
                + "The value is two floating point numbers showing XXX, for example XXX.");
        options.addOption("l", SITE_LIST, true, "The name of the HTML file to generate with the "
                + "list of web sites to visit. Required.");
        options.addOption("h", HELP, false, "Print this message and exit. Optional.");
        return options;
    }

    private void printError(String message, Options options) {
        println("ERROR: " + message);
        println("");
        printHelp(options);
    }

    private void println(String s) {
        System.out.println(s);
    }

    private void printHelp(Options options) {
        HelpFormatter formatter = new HelpFormatter();
        formatter.setWidth(100);

        String header = "Searches companies by keywords in the specified area and writes their ids "
                + "to the output file.";
        formatter.printHelp("gmSearch", header, options, null);
    }

    private static class SLGOptions {
        Reader scrapedPlaces;
        Reader visitedSites;
        Writer siteList;
    }
}